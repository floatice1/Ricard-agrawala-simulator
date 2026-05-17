package edu.pswk.ricart.algorithm;

import edu.pswk.ricart.grpc.RequestMessage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Thread-safe queue for deferred request messages in the Ricart-Agrawala
 * mutual exclusion algorithm.
 * <p>
 * Nodes defer replies to some incoming {@link RequestMessage}s while they are
 * in the critical section or waiting to enter it. These pending requests are
 * stored in the {@link RequestQueue} and can be drained in a single, atomic
 * operation when the node leaves the critical section.
 * </p>
 */
public final class RequestQueue {

    private static final int INITIAL_CAPACITY = 0;

    private final ConcurrentLinkedDeque<RequestMessage> deque;

    /**
     * Creates an empty, thread-safe request queue.
     */
    public RequestQueue() {
        this.deque = new ConcurrentLinkedDeque<>();
    }

    /**
     * Enqueues a deferred {@link RequestMessage} for later processing.
     * <p>
     * The operation is safe to call from multiple threads concurrently.
     * </p>
     *
     * @param message non-null request message to enqueue
     */
    public void enqueue(final RequestMessage message) {
        final RequestMessage nonNullMessage = Objects.requireNonNull(message, "message must not be null");
        deque.addLast(nonNullMessage);
    }

    /**
     * Discards all deferred requests without sending replies.
     * Used when a node is recovered and its pending state must be reset.
     */
    public void clear() {
        deque.clear();
    }

    /**
     * Removes all currently queued requests and returns them in the order in
     * which they were originally enqueued.
     * <p>
     * The method is linearizable: concurrent enqueues that happen before the
     * drain are included, while enqueues after it will remain in the queue.
     * </p>
     *
     * @return immutable list containing all drained requests
     */
    public List<RequestMessage> drainAll() {
        final List<RequestMessage> drained = new ArrayList<>(INITIAL_CAPACITY);
        RequestMessage polled;
        while ((polled = deque.pollFirst()) != null) {
            drained.add(polled);
        }
        return Collections.unmodifiableList(drained);
    }
}

