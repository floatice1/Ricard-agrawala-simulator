package edu.pswk.ricart.algorithm;

import edu.pswk.ricart.domain.LamportClock;
import edu.pswk.ricart.domain.Node;
import edu.pswk.ricart.domain.NodeState;
import edu.pswk.ricart.grpc.ReplyMessage;
import edu.pswk.ricart.grpc.RequestMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Core implementation of the Ricart-Agrawala mutual exclusion algorithm for
 * a single logical node. The service coordinates access to the critical
 * section by exchanging request and reply messages with other nodes and
 * maintains local state using a Lamport logical clock.
 */
public final class RicartAgrawalaService {

    private static final Logger LOGGER = LoggerFactory.getLogger(RicartAgrawalaService.class);
    private static final String MDC_NODE_ID = "nodeId";

    private static final long DEFAULT_REPLY_TIMEOUT_MILLIS = TimeUnit.SECONDS.toMillis(5);

    private final String nodeId;
    private final List<Node> peers;
    private final LamportClock clock;
    private final RequestQueue deferredQueue;
    private final ReentrantLock stateLock;
    private final NodeClient nodeClient;
    private final WebSocketEventPublisher eventPublisher;
    private final FaultInjectionService faultInjectionService;
    private final long replyTimeoutMillis;

    private NodeState currentState;

    /**
     * Creates a new Ricart-Agrawala service instance.
     *
     * @param localNode            local node descriptor
     * @param peers                list of peers participating in the algorithm
     * @param clock                Lamport clock instance
     * @param deferredQueue        queue for deferred requests
     * @param nodeClient           client used to send gRPC messages
     * @param eventPublisher       publisher used to emit WebSocket events
     * @param faultInjectionService service responsible for injecting faults
     */
    public RicartAgrawalaService(
            final Node localNode,
            final List<Node> peers,
            final LamportClock clock,
            final RequestQueue deferredQueue,
            final NodeClient nodeClient,
            final WebSocketEventPublisher eventPublisher,
            final FaultInjectionService faultInjectionService
    ) {
        this(localNode, peers, clock, deferredQueue, nodeClient, eventPublisher, faultInjectionService,
                DEFAULT_REPLY_TIMEOUT_MILLIS);
    }

    /**
     * Creates a new Ricart-Agrawala service instance with an explicit reply
     * timeout. This constructor is primarily intended for tests.
     *
     * @param localNode             local node descriptor
     * @param peers                 list of peers participating in the algorithm
     * @param clock                 Lamport clock instance
     * @param deferredQueue         queue for deferred requests
     * @param nodeClient            client used to send gRPC messages
     * @param eventPublisher        publisher used to emit WebSocket events
     * @param faultInjectionService service responsible for injecting faults
     * @param replyTimeoutMillis    timeout for reply messages in milliseconds
     */
    public RicartAgrawalaService(
            final Node localNode,
            final List<Node> peers,
            final LamportClock clock,
            final RequestQueue deferredQueue,
            final NodeClient nodeClient,
            final WebSocketEventPublisher eventPublisher,
            final FaultInjectionService faultInjectionService,
            final long replyTimeoutMillis
    ) {
        this.nodeId = Objects.requireNonNull(localNode, "localNode must not be null").nodeId();
        this.peers = List.copyOf(Objects.requireNonNull(peers, "peers must not be null"));
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.deferredQueue = Objects.requireNonNull(deferredQueue, "deferredQueue must not be null");
        this.nodeClient = Objects.requireNonNull(nodeClient, "nodeClient must not be null");
        this.eventPublisher = Objects.requireNonNull(eventPublisher, "eventPublisher must not be null");
        this.faultInjectionService = Objects.requireNonNull(faultInjectionService, "faultInjectionService must not be null");
        this.replyTimeoutMillis = replyTimeoutMillis;
        this.stateLock = new ReentrantLock();
        this.currentState = new NodeState.Released("initially released");
    }

    /**
     * Executes the REQUEST part of the algorithm for the local node and,
     * upon success, marks the state as {@link NodeState.Held}. This method
     * blocks the calling thread until either all non-faulty peers reply or
     * the configured timeout elapses for some of them.
     */
    public void requestCriticalSection() {
        withNodeMdc(() -> {
            stateLock.lock();
            try {
                final long timestamp = clock.tick();
                final NodeState previous = currentState;
                currentState = new NodeState.Wanted(timestamp, "requesting critical section");
                publishStateChange(previous, currentState);

                final Set<String> awaitingReplies = new HashSet<>();
                for (Node peer : peers) {
                    if (faultInjectionService.isCrashed(peer.nodeId())) {
                        continue;
                    }
                    awaitingReplies.add(peer.nodeId());
                }

                final RequestMessage request = RequestMessage.newBuilder()
                        .setTimestamp(timestamp)
                        .setNodeId(nodeId)
                        .build();

                for (Node peer : peers) {
                    final String targetId = peer.nodeId();
                    if (!awaitingReplies.contains(targetId)) {
                        continue;
                    }
                    publishMessageSent(nodeId, targetId, "REQUEST", timestamp);
                    try {
                        final ReplyMessage reply = nodeClient.sendRequest(targetId, request, replyTimeoutMillis);
                        if (!reply.getGranted()) {
                            throw new IllegalStateException("Reply not granted from " + targetId);
                        }
                        awaitingReplies.remove(targetId);
                    } catch (RuntimeException ex) {
                        awaitingReplies.remove(targetId);
                        faultInjectionService.markCrashed(targetId);
                        publishTimeout(nodeId, targetId);
                        LOGGER.warn("Timeout or failure when waiting for reply from {}", targetId, ex);
                    }
                }

                final NodeState from = currentState;
                currentState = new NodeState.Held(timestamp, "entered critical section");
                publishStateChange(from, currentState);
            } finally {
                stateLock.unlock();
            }
        });
    }

    /**
     * Releases the critical section and sends replies to any deferred
     * requests that were queued while the node was in {@link NodeState.Held}
     * or {@link NodeState.Wanted}.
     */
    public void releaseCriticalSection() {
        withNodeMdc(() -> {
            stateLock.lock();
            try {
                final NodeState from = currentState;
                currentState = new NodeState.Released("released critical section");
                publishStateChange(from, currentState);

                deferredQueue.drainAll().forEach(request -> {
                    final String targetId = request.getNodeId();
                    final ReplyMessage reply = ReplyMessage.newBuilder()
                            .setFromNodeId(nodeId)
                            .setGranted(true)
                            .build();
                    publishMessageSent(nodeId, targetId, "REPLY", request.getTimestamp());
                    nodeClient.sendReply(targetId, reply);
                });
            } finally {
                stateLock.unlock();
            }
        });
    }

    /**
     * Applies the decision rules for an incoming request from another node
     * and either sends a reply immediately or defers it by enqueuing the
     * request.
     *
     * @param fromNodeId identifier of the requesting node
     * @param timestamp  Lamport timestamp of the request
     */
    public void handleIncomingRequest(final String fromNodeId, final long timestamp) {
        withNodeMdc(() -> {
            stateLock.lock();
            try {
                final NodeState stateSnapshot = currentState;
                final boolean shouldDefer;

                if (stateSnapshot instanceof NodeState.Held) {
                    shouldDefer = true;
                } else if (stateSnapshot instanceof NodeState.Wanted wantedState) {
                    final long localTs = wantedState.timestamp();
                    shouldDefer = compareRequest(localTs, nodeId, timestamp, fromNodeId) < 0;
                } else {
                    shouldDefer = false;
                }

                final RequestMessage request = RequestMessage.newBuilder()
                        .setTimestamp(timestamp)
                        .setNodeId(fromNodeId)
                        .build();

                if (shouldDefer) {
                    deferredQueue.enqueue(request);
                    LOGGER.info("Deferring request from {}", fromNodeId);
                } else {
                    final ReplyMessage reply = ReplyMessage.newBuilder()
                            .setFromNodeId(nodeId)
                            .setGranted(true)
                            .build();
                    publishMessageSent(nodeId, fromNodeId, "REPLY", timestamp);
                    nodeClient.sendReply(fromNodeId, reply);
                }
            } finally {
                stateLock.unlock();
            }
        });
    }

    /**
     * Returns the current state of the node. The value is a snapshot and may
     * change immediately after the call returns.
     *
     * @return current node state
     */
    public NodeState currentState() {
        stateLock.lock();
        try {
            return currentState;
        } finally {
            stateLock.unlock();
        }
    }

    private int compareRequest(final long tsA, final String nodeA, final long tsB, final String nodeB) {
        if (tsA < tsB) {
            return -1;
        }
        if (tsA > tsB) {
            return 1;
        }
        return nodeA.compareTo(nodeB);
    }

    private void publishStateChange(final NodeState from, final NodeState to) {
        final long ts = clock.get();
        final String payload = """
                {"type":"STATE_CHANGE","nodeId":"%s","from":"%s","to":"%s","timestamp":%d}
                """.formatted(nodeId, stateName(from), stateName(to), ts);
        eventPublisher.publish(payload.trim());
    }

    private void publishMessageSent(final String from, final String to, final String msgType, final long lamportTs) {
        final String payload = """
                {"type":"MESSAGE_SENT","from":"%s","to":"%s","msgType":"%s","lamportTs":%d}
                """.formatted(from, to, msgType, lamportTs);
        eventPublisher.publish(payload.trim());
    }

    private void publishTimeout(final String waitingNode, final String crashedNode) {
        final String payload = """
                {"type":"TIMEOUT","waitingNode":"%s","crashedNode":"%s"}
                """.formatted(waitingNode, crashedNode);
        eventPublisher.publish(payload.trim());
    }

    private String stateName(final NodeState state) {
        if (state instanceof NodeState.Released) {
            return "RELEASED";
        }
        if (state instanceof NodeState.Wanted) {
            return "WANTED";
        }
        if (state instanceof NodeState.Held) {
            return "HELD";
        }
        if (state instanceof NodeState.Crashed) {
            return "CRASHED";
        }
        return "UNKNOWN";
    }

    private void withNodeMdc(final Runnable runnable) {
        MDC.put(MDC_NODE_ID, nodeId);
        try {
            runnable.run();
        } finally {
            MDC.remove(MDC_NODE_ID);
        }
    }

    /**
     * Abstraction over the gRPC client responsible for exchanging request and
     * reply messages with remote nodes.
     */
    public interface NodeClient {

        /**
         * Sends a request message and waits for a reply or timeout.
         *
         * @param targetNodeId       identifier of the target node
         * @param requestMessage     request payload
         * @param timeoutMillis      maximum time to wait in milliseconds
         * @return reply message
         */
        ReplyMessage sendRequest(String targetNodeId, RequestMessage requestMessage, long timeoutMillis);

        /**
         * Sends a reply message without waiting for a response.
         *
         * @param targetNodeId identifier of the target node
         * @param replyMessage reply payload
         */
        void sendReply(String targetNodeId, ReplyMessage replyMessage);
    }

    /**
     * Abstraction over the fault injection subsystem used to simulate crash
     * and timeout scenarios for particular nodes.
     */
    public interface FaultInjectionService {

        /**
         * Indicates whether the given node is already considered crashed.
         *
         * @param nodeId node identifier
         * @return {@code true} if previously marked as crashed
         */
        boolean isCrashed(String nodeId);

        /**
         * Marks the given node as crashed from the point of view of the local
         * node. Subsequent operations may ignore it.
         *
         * @param nodeId node identifier
         */
        void markCrashed(String nodeId);
    }

    /**
     * Abstraction for emitting JSON-formatted events to the WebSocket layer.
     */
    public interface WebSocketEventPublisher {

        /**
         * Publishes a single JSON payload to the frontend.
         *
         * @param jsonPayload JSON string representing the event
         */
        void publish(String jsonPayload);
    }
}

