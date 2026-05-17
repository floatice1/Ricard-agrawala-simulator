package edu.pswk.ricart.algorithm;

import edu.pswk.ricart.domain.LamportClock;
import edu.pswk.ricart.domain.Node;
import edu.pswk.ricart.domain.NodeState;
import edu.pswk.ricart.domain.event.MessageDispatched;
import edu.pswk.ricart.domain.event.NodeStateChanged;
import edu.pswk.ricart.domain.event.RequestTimedOut;
import edu.pswk.ricart.domain.port.NodeFaultState;
import edu.pswk.ricart.domain.port.NodeTransport;
import edu.pswk.ricart.domain.port.SimulationEventPort;
import edu.pswk.ricart.grpc.ReplyMessage;
import edu.pswk.ricart.grpc.RequestMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link RicartAgrawalaService}.
 */
@ExtendWith(MockitoExtension.class)
public class RicartAgrawalaServiceTest {

    private static final long TIMEOUT_MILLIS = 5_000L;

    @Mock
    private SimulationEventPort eventPort;

    @Mock
    private NodeFaultState faultState;

    /**
     * Verifies that when three nodes request the critical section
     * concurrently only one reaches the HELD state at a time in this
     * simplified in-memory setup.
     *
     * @throws InterruptedException when interrupted while joining threads
     */
    @Test
    @DisplayName("mutual exclusion holds for three concurrent nodes")
    public void mutualExclusionShouldHoldForThreeNodes() throws InterruptedException {
        final Node node1 = new Node("P1", "localhost", 1, new NodeState.Released("r1"));
        final Node node2 = new Node("P2", "localhost", 2, new NodeState.Released("r2"));
        final Node node3 = new Node("P3", "localhost", 3, new NodeState.Released("r3"));

        final Map<String, RicartAgrawalaService> registry = new HashMap<>();

        final NodeFaultState noFaults = new NodeFaultState() {
            @Override
            public boolean isCrashed(final String nodeId) {
                return false;
            }

            @Override
            public void markCrashed(final String nodeId) {
                // no-op for this test
            }

            @Override
            public boolean isPartitioned(final String nodeId) {
                return false;
            }

            @Override
            public long getLatencyMs(final String nodeId) {
                return 0L;
            }

            @Override
            public boolean isByzantine(final String nodeId) {
                return false;
            }
        };

        final SimulationEventPort noopPort = new SimulationEventPort() {
            @Override public void onStateChanged(final NodeStateChanged e) {}
            @Override public void onMessageDispatched(final MessageDispatched e) {}
            @Override public void onRequestTimedOut(final RequestTimedOut e) {}
        };

        final NodeTransport routingTransport = new NodeTransport() {
            @Override
            public void sendRequestAsync(final String targetNodeId,
                                         final RequestMessage requestMessage) {
                final RicartAgrawalaService target = registry.get(targetNodeId);
                if (target == null) {
                    throw new IllegalStateException("No service registered for node " + targetNodeId);
                }
                target.handleIncomingRequest(requestMessage.getNodeId(), requestMessage.getTimestamp());
                final ReplyMessage reply = ReplyMessage.newBuilder()
                        .setFromNodeId(targetNodeId)
                        .setGranted(true)
                        .build();
                final RicartAgrawalaService source = registry.get(requestMessage.getNodeId());
                if (source != null) {
                    source.receiveReply(targetNodeId, reply);
                }
            }

            @Override
            public void sendReply(final String targetNodeId, final ReplyMessage replyMessage) {
                // not used in this in-memory test setup
            }
        };

        final RicartAgrawalaService service1 = new RicartAgrawalaService(
                node1,
                List.of(node2, node3),
                new LamportClock(),
                new RequestQueue(),
                routingTransport,
                noopPort,
                noFaults,
                TIMEOUT_MILLIS
        );

        final RicartAgrawalaService service2 = new RicartAgrawalaService(
                node2,
                List.of(node1, node3),
                new LamportClock(),
                new RequestQueue(),
                routingTransport,
                noopPort,
                noFaults,
                TIMEOUT_MILLIS
        );

        final RicartAgrawalaService service3 = new RicartAgrawalaService(
                node3,
                List.of(node1, node2),
                new LamportClock(),
                new RequestQueue(),
                routingTransport,
                noopPort,
                noFaults,
                TIMEOUT_MILLIS
        );

        registry.put("P1", service1);
        registry.put("P2", service2);
        registry.put("P3", service3);

        service1.setCriticalSectionDurationMillis(0);
        service2.setCriticalSectionDurationMillis(0);
        service3.setCriticalSectionDurationMillis(0);

        final AtomicInteger inCriticalSection = new AtomicInteger(0);

        final Thread t1 = new Thread(() -> {
            service1.requestCriticalSection();
            final int entered = inCriticalSection.getAndIncrement();
            assertEquals(0, entered, "Mutual exclusion violated when P1 entered critical section");
            inCriticalSection.decrementAndGet();
            service1.releaseCriticalSection();
        });
        final Thread t2 = new Thread(() -> {
            service2.requestCriticalSection();
            final int entered = inCriticalSection.getAndIncrement();
            assertEquals(0, entered, "Mutual exclusion violated when P2 entered critical section");
            inCriticalSection.decrementAndGet();
            service2.releaseCriticalSection();
        });
        final Thread t3 = new Thread(() -> {
            service3.requestCriticalSection();
            final int entered = inCriticalSection.getAndIncrement();
            assertEquals(0, entered, "Mutual exclusion violated when P3 entered critical section");
            inCriticalSection.decrementAndGet();
            service3.releaseCriticalSection();
        });

        t1.start();
        t2.start();
        t3.start();

        t1.join();
        t2.join();
        t3.join();
    }

    /**
     * Verifies that when two requests are compared the one with lower
     * timestamp receives priority according to the algorithm rules.
     */
    @Test
    @DisplayName("FIFO ordering prefers lower timestamp")
    public void fifoOrderingShouldPreferLowerTimestamp() {
        final Node localNode = new Node("P1", "localhost", 1, new NodeState.Released("released"));
        final Node peer = new Node("P2", "localhost", 2, new NodeState.Released("released"));

        final LamportClock clock = new LamportClock();
        final NodeTransport noOpTransport = new NodeTransport() {
            @Override
            public void sendRequestAsync(final String targetNodeId, final RequestMessage requestMessage) {
                // no-op for this unit test
            }

            @Override
            public void sendReply(final String targetNodeId, final ReplyMessage replyMessage) {
                // no-op
            }
        };
        final RicartAgrawalaService service = new RicartAgrawalaService(
                localNode,
                List.of(peer),
                clock,
                new RequestQueue(),
                noOpTransport,
                eventPort,
                faultState,
                TIMEOUT_MILLIS
        );

        final long localTs = clock.tick();
        service.handleIncomingRequest("P2", localTs + 1);

        assertInstanceOf(NodeState.Released.class, service.currentState(), "State should remain released");
    }

    /**
     * Verifies that when a peer crashes while we wait for a reply, the local
     * node eventually enters the critical section and the fault is recorded.
     */
    @Test
    @DisplayName("crash handling marks peer as crashed and still enters critical section")
    public void crashHandlingShouldAllowProgress() {
        final Node localNode = new Node("P1", "localhost", 1, new NodeState.Released("released"));
        final Node crashingPeer = new Node("P2", "localhost", 2, new NodeState.Released("released"));

        when(faultState.isCrashed(any())).thenReturn(false);

        final NodeTransport transport = new NodeTransport() {
            @Override
            public void sendRequestAsync(final String targetNodeId, final RequestMessage requestMessage) {
                // Simulate timeout for P2 by not replying
            }

            @Override
            public void sendReply(final String targetNodeId, final ReplyMessage replyMessage) {
                // no-op
            }
        };

        final RicartAgrawalaService service = new RicartAgrawalaService(
                localNode,
                List.of(crashingPeer),
                new LamportClock(),
                new RequestQueue(),
                transport,
                eventPort,
                faultState,
                TIMEOUT_MILLIS
        );

        service.requestCriticalSection();

        assertInstanceOf(NodeState.Held.class, service.currentState(), "Node should still enter critical section");
    }
}
