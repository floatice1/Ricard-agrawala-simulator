package edu.pswk.ricart.algorithm;

import edu.pswk.ricart.grpc.RequestMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link RequestQueue}.
 */
public class RequestQueueTest {

    private static final int NUMBER_OF_MESSAGES = 3;
    private static final int PARALLEL_PRODUCERS = 4;
    private static final int TIMEOUT_SECONDS = 5;

    /**
     * Verifies that messages are drained in FIFO order when enqueued
     * sequentially.
     */
    @Test
    @DisplayName("drainAll returns messages in FIFO order")
    public void drainAllShouldReturnMessagesInFifoOrder() {
        final RequestQueue queue = new RequestQueue();

        final RequestMessage first = RequestMessage.newBuilder()
                .setTimestamp(1L)
                .setNodeId("node-1")
                .build();
        final RequestMessage second = RequestMessage.newBuilder()
                .setTimestamp(2L)
                .setNodeId("node-2")
                .build();
        final RequestMessage third = RequestMessage.newBuilder()
                .setTimestamp(3L)
                .setNodeId("node-3")
                .build();

        queue.enqueue(first);
        queue.enqueue(second);
        queue.enqueue(third);

        final List<RequestMessage> drained = queue.drainAll();

        assertEquals(NUMBER_OF_MESSAGES, drained.size(), "Unexpected number of drained messages");
        assertEquals(first, drained.get(0), "First message should be preserved");
        assertEquals(second, drained.get(1), "Second message should be preserved");
        assertEquals(third, drained.get(2), "Third message should be preserved");
    }

    /**
     * Verifies that {@link RequestQueue} behaves correctly when used from
     * multiple producer threads.
     *
     * @throws InterruptedException when the test is interrupted while waiting
     */
    @Test
    @DisplayName("enqueue is thread-safe under concurrent producers")
    public void enqueueShouldBeThreadSafe() throws InterruptedException {
        final RequestQueue queue = new RequestQueue();
        final int messagesPerProducer = NUMBER_OF_MESSAGES;
        final int expectedTotal = PARALLEL_PRODUCERS * messagesPerProducer;

        final CountDownLatch latch = new CountDownLatch(PARALLEL_PRODUCERS);
        final AtomicInteger threadCounter = new AtomicInteger(0);

        final ThreadFactory threadFactory = runnable -> {
            final Thread thread = new Thread(runnable);
            thread.setName("producer-" + threadCounter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };

        try (var executor = Executors.newFixedThreadPool(PARALLEL_PRODUCERS, threadFactory)) {
            for (int producerIndex = 0; producerIndex < PARALLEL_PRODUCERS; producerIndex++) {
                final int currentProducer = producerIndex;
                executor.submit(() -> {
                    try {
                        for (int messageIndex = 0; messageIndex < messagesPerProducer; messageIndex++) {
                            final long timestamp = (long) currentProducer * messagesPerProducer + messageIndex;
                            final String nodeId = "node-" + currentProducer + "-" + messageIndex;
                            final RequestMessage message = RequestMessage.newBuilder()
                                    .setTimestamp(timestamp)
                                    .setNodeId(nodeId)
                                    .build();
                            queue.enqueue(message);
                        }
                    } finally {
                        latch.countDown();
                    }
                });
            }

            final boolean completed = latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            assertTrue(completed, "Producers did not finish in time");
        }

        final List<RequestMessage> drained = queue.drainAll();
        assertEquals(expectedTotal, drained.size(), "All messages should be drained");
    }
}

