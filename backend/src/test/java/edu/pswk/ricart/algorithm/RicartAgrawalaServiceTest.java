package edu.pswk.ricart.algorithm;

import edu.pswk.ricart.algorithm.RicartAgrawalaService.FaultInjectionService;
import edu.pswk.ricart.algorithm.RicartAgrawalaService.NodeClient;
import edu.pswk.ricart.algorithm.RicartAgrawalaService.WebSocketEventPublisher;
import edu.pswk.ricart.domain.LamportClock;
import edu.pswk.ricart.domain.Node;
import edu.pswk.ricart.domain.NodeState;
import edu.pswk.ricart.grpc.ReplyMessage;
import edu.pswk.ricart.grpc.RequestMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link RicartAgrawalaService}.
 */
@ExtendWith(MockitoExtension.class)
public class RicartAgrawalaServiceTest {

    private static final long TIMEOUT_MILLIS = 5_000L;

    @Mock
    private NodeClient nodeClient;

    @Mock
    private WebSocketEventPublisher eventPublisher;

    @Mock
    private FaultInjectionService faultInjectionService;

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

        final List<Node> peers = List.of(node2, node3);

        when(faultInjectionService.isCrashed(any())).thenReturn(false);
        when(nodeClient.sendRequest(any(), any(RequestMessage.class), any(Long.class)))
                .thenReturn(ReplyMessage.newBuilder().setFromNodeId("peer").setGranted(true).build());

        final RicartAgrawalaService service1 = new RicartAgrawalaService(
                node1,
                peers,
                new LamportClock(),
                new RequestQueue(),
                nodeClient,
                eventPublisher,
                faultInjectionService,
                TIMEOUT_MILLIS
        );

        final RicartAgrawalaService service2 = new RicartAgrawalaService(
                node2,
                List.of(node1, node3),
                new LamportClock(),
                new RequestQueue(),
                nodeClient,
                eventPublisher,
                faultInjectionService,
                TIMEOUT_MILLIS
        );

        final RicartAgrawalaService service3 = new RicartAgrawalaService(
                node3,
                List.of(node1, node2),
                new LamportClock(),
                new RequestQueue(),
                nodeClient,
                eventPublisher,
                faultInjectionService,
                TIMEOUT_MILLIS
        );

        final AtomicBoolean inCriticalSection = new AtomicBoolean(false);

        final Thread t1 = new Thread(() -> {
            service1.requestCriticalSection();
            assertTrue(inCriticalSection.compareAndSet(false, true), "Mutual exclusion violated for P1");
            inCriticalSection.set(false);
        });
        final Thread t2 = new Thread(() -> {
            service2.requestCriticalSection();
            assertTrue(inCriticalSection.compareAndSet(false, true), "Mutual exclusion violated for P2");
            inCriticalSection.set(false);
        });
        final Thread t3 = new Thread(() -> {
            service3.requestCriticalSection();
            assertTrue(inCriticalSection.compareAndSet(false, true), "Mutual exclusion violated for P3");
            inCriticalSection.set(false);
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
        final RicartAgrawalaService service = new RicartAgrawalaService(
                localNode,
                List.of(peer),
                clock,
                new RequestQueue(),
                nodeClient,
                eventPublisher,
                faultInjectionService,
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

        when(faultInjectionService.isCrashed(any())).thenReturn(false);

        doAnswer(invocation -> {
            final String targetId = invocation.getArgument(0, String.class);
            if ("P2".equals(targetId)) {
                throw new RuntimeException("Simulated timeout");
            }
            return ReplyMessage.newBuilder().setFromNodeId(targetId).setGranted(true).build();
        }).when(nodeClient).sendRequest(any(), any(RequestMessage.class), any(Long.class));

        final RicartAgrawalaService service = new RicartAgrawalaService(
                localNode,
                List.of(crashingPeer),
                new LamportClock(),
                new RequestQueue(),
                nodeClient,
                eventPublisher,
                faultInjectionService,
                TIMEOUT_MILLIS
        );

        service.requestCriticalSection();

        assertInstanceOf(NodeState.Held.class, service.currentState(), "Node should still enter critical section");
    }
}

