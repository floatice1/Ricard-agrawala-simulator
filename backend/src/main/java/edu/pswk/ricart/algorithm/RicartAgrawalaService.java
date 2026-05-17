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
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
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
    private static final long DEFAULT_CS_DURATION_MILLIS = TimeUnit.SECONDS.toMillis(5);

    private final String nodeId;
    private final List<Node> peers;
    private final LamportClock clock;
    private final RequestQueue deferredQueue;
    private final ReentrantLock stateLock;
    private final NodeClient nodeClient;
    private final WebSocketEventPublisher eventPublisher;
    private final FaultInjectionService faultInjectionService;
    private final long replyTimeoutMillis;
    private volatile long criticalSectionDurationMillis;

    private final ScheduledExecutorService scheduler;
    private final Map<String, CompletableFuture<ReplyMessage>> pendingReplies;
    private NodeState currentState;

    /**
     * Creates a new Ricart-Agrawala service instance with default timeouts.
     *
     * @param localNode             local node descriptor
     * @param peers                 list of peers participating in the algorithm
     * @param clock                 Lamport clock instance
     * @param deferredQueue         queue for deferred requests
     * @param nodeClient            client used to send gRPC messages
     * @param eventPublisher        publisher used to emit WebSocket events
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
                DEFAULT_REPLY_TIMEOUT_MILLIS, DEFAULT_CS_DURATION_MILLIS);
    }

    /**
     * Creates a new Ricart-Agrawala service instance with an explicit reply
     * timeout and the default critical section duration.
     * This constructor preserves backward compatibility for existing tests.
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
        this(localNode, peers, clock, deferredQueue, nodeClient, eventPublisher, faultInjectionService,
                replyTimeoutMillis, DEFAULT_CS_DURATION_MILLIS);
    }

    /**
     * Creates a new Ricart-Agrawala service instance with explicit timeouts.
     * This constructor is primarily intended for tests.
     *
     * @param localNode                     local node descriptor
     * @param peers                         list of peers participating in the algorithm
     * @param clock                         Lamport clock instance
     * @param deferredQueue                 queue for deferred requests
     * @param nodeClient                    client used to send gRPC messages
     * @param eventPublisher                publisher used to emit WebSocket events
     * @param faultInjectionService         service responsible for injecting faults
     * @param replyTimeoutMillis            timeout for reply messages in milliseconds
     * @param criticalSectionDurationMillis how long the node holds the CS before releasing
     */
    public RicartAgrawalaService(
            final Node localNode,
            final List<Node> peers,
            final LamportClock clock,
            final RequestQueue deferredQueue,
            final NodeClient nodeClient,
            final WebSocketEventPublisher eventPublisher,
            final FaultInjectionService faultInjectionService,
            final long replyTimeoutMillis,
            final long criticalSectionDurationMillis
    ) {
        this.nodeId = Objects.requireNonNull(localNode, "localNode must not be null").nodeId();
        this.peers = List.copyOf(Objects.requireNonNull(peers, "peers must not be null"));
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.deferredQueue = Objects.requireNonNull(deferredQueue, "deferredQueue must not be null");
        this.nodeClient = Objects.requireNonNull(nodeClient, "nodeClient must not be null");
        this.eventPublisher = Objects.requireNonNull(eventPublisher, "eventPublisher must not be null");
        this.faultInjectionService = Objects.requireNonNull(faultInjectionService, "faultInjectionService must not be null");
        this.replyTimeoutMillis = replyTimeoutMillis;
        this.criticalSectionDurationMillis = criticalSectionDurationMillis;
        this.stateLock = new ReentrantLock();
        this.scheduler = Executors.newSingleThreadScheduledExecutor();
        this.pendingReplies = new ConcurrentHashMap<>();
        this.currentState = new NodeState.Released("initially released");
    }

    /**
     * Updates the duration this node spends in the HELD state before
     * {@link #releaseCriticalSection()} is expected to be called.
     * The change takes effect on the next invocation of
     * {@link #releaseCriticalSection()}.
     *
     * @param durationMillis new CS hold duration in milliseconds
     */
    public void setCriticalSectionDurationMillis(final long durationMillis) {
        this.criticalSectionDurationMillis = durationMillis;
    }

    /**
     * Executes the REQUEST part of the algorithm for the local node and,
     * upon success, marks the state as {@link NodeState.Held}. This method
     * blocks the calling thread until either all non-faulty peers reply or
     * the configured timeout elapses for some of them.
     */
    public void requestCriticalSection() {
        withNodeMdc(() -> {
            final long timestamp;

            // Step 1: transition to WANTED under the lock so that incoming
            // requests observe a consistent state while this node is waiting
            // for replies over the network.
            stateLock.lock();
            try {
                timestamp = clock.tick();
                final NodeState previous = currentState;
                currentState = new NodeState.Wanted(timestamp, "requesting critical section");
                publishStateChange(previous, currentState, timestamp);
            } finally {
                stateLock.unlock();
            }

            LOGGER.info("=== requestCriticalSection peers={} ===", 
                peers.stream().map(Node::nodeId).toList());

            // Step 2: send REQUEST messages and wait for replies without
            // holding the lock. This avoids blocking handleIncomingRequest
            // on other nodes and prevents potential deadlocks caused by
            // performing network I/O while holding stateLock.
            final Set<String> awaitingReplies = new HashSet<>();
            final Set<CompletableFuture<ReplyMessage>> futures = new HashSet<>();
            for (Node peer : peers) {
                if (faultInjectionService.isCrashed(peer.nodeId())) {
                    continue;
                }
                final String peerId = peer.nodeId();
                awaitingReplies.add(peerId);
                final CompletableFuture<ReplyMessage> future = new CompletableFuture<>();
                pendingReplies.put(peerId, future);
                futures.add(future);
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
                nodeClient.sendRequestAsync(targetId, request);
            }

            try {
                CompletableFuture
                        .allOf(futures.toArray(CompletableFuture[]::new))
                        .get(replyTimeoutMillis, TimeUnit.MILLISECONDS);
            } catch (Exception ex) {
                // On timeout or interruption, publish TIMEOUT events for peers
                // whose replies did not arrive, but do not automatically mark
                // them as crashed. This allows the administrator to inject
                // faults explicitly via the control panel.
                for (String peerId : awaitingReplies) {
                    final CompletableFuture<ReplyMessage> future = pendingReplies.get(peerId);
                    if (future != null && !future.isDone()) {
                        publishTimeout(nodeId, peerId);
                    }
                }
                LOGGER.warn("Timeout or failure while waiting for replies in requestCriticalSection for node {}", nodeId, ex);
            } finally {
                // Clean up pending entries for this round
                for (String peerId : awaitingReplies) {
                    pendingReplies.remove(peerId);
                }
            }

            // Step 3: once all relevant replies have been received (or peers
            // marked as crashed), enter HELD under the lock so that subsequent
            // incoming requests see the correct state, and schedule an
            // automatic release of the critical section after the configured
            // duration.
            stateLock.lock();
            try {
                final NodeState from = currentState;
                final long heldTs = clock.tick();
                currentState = new NodeState.Held(heldTs, "entered critical section");
                publishStateChange(from, currentState, heldTs);
            } finally {
                stateLock.unlock();
            }

            scheduler.schedule(this::releaseCriticalSection, 0L, TimeUnit.MILLISECONDS);
        });
    }

    /**
     * Simulates the node working inside the critical section for
     * {@code criticalSectionDurationMillis} milliseconds and then releases it,
     * sending replies to any deferred requests that were queued while the node
     * was in {@link NodeState.Held} or {@link NodeState.Wanted}.
     * <p>
     * The {@link Thread#sleep} call blocks the calling thread for the configured
     * duration before the HELD → RELEASED transition is published.
     * </p>
     */
    public void releaseCriticalSection() {
        withNodeMdc(() -> {
            sleepForCsDuration();

            final List<RequestMessage> deferred;
            stateLock.lock();
            try {
                if (!(currentState instanceof NodeState.Held)) {
                    return;
                }
                final NodeState from = currentState;
                final long releaseTs = clock.tick();
                currentState = new NodeState.Released("released critical section");
                publishStateChange(from, currentState, releaseTs);
                deferred = deferredQueue.drainAll();
            } finally {
                stateLock.unlock();
            }

            deferred.forEach(request -> {
                final String targetId = request.getNodeId();
                final long deferredReplyTs = clock.tick();
                final ReplyMessage reply = ReplyMessage.newBuilder()
                        .setFromNodeId(nodeId)
                        .setGranted(true)
                        .setTimestamp(deferredReplyTs)
                        .build();
                publishMessageSent(nodeId, targetId, "REPLY", deferredReplyTs);
                nodeClient.sendReply(targetId, reply);
            });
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
        LOGGER.info("=== handleIncomingRequest CALLED === node={} from={}",
                nodeId, fromNodeId);
        withNodeMdc(() -> {
            final boolean shouldDefer;
            final RequestMessage request;

            stateLock.lock();
            try {
                clock.update(timestamp);
                final NodeState stateSnapshot = currentState;
                final String decision;

                if (stateSnapshot instanceof NodeState.Held) {
                    shouldDefer = true;
                    decision = "DEFER_HELD";
                } else if (stateSnapshot instanceof NodeState.Wanted wantedState) {
                    final long localTs = wantedState.timestamp();
                    final int cmp = compareRequest(localTs, nodeId, timestamp, fromNodeId);
                    shouldDefer = cmp < 0;
                    decision = shouldDefer
                            ? "DEFER_WANTED_WITH_HIGHER_PRIORITY"
                            : "REPLY_WANTED_WITH_LOWER_PRIORITY";
                } else {
                    shouldDefer = false;
                    decision = "REPLY_OTHER_STATE";
                }

                request = RequestMessage.newBuilder()
                        .setTimestamp(timestamp)
                        .setNodeId(fromNodeId)
                        .build();

                LOGGER.debug(
                        "Node {} in state {} received REQUEST from {} at ts={} — decision: {}",
                        nodeId,
                        stateName(stateSnapshot),
                        fromNodeId,
                        timestamp,
                        decision
                );

                if (shouldDefer) {
                    deferredQueue.enqueue(request);
                    LOGGER.info("Deferring request from {}", fromNodeId);
                }
            } finally {
                stateLock.unlock();
            }

            if (!shouldDefer) {
                LOGGER.info("=== SENDING REPLY === node={} to={}", nodeId, fromNodeId);
                final long replyTs = clock.tick();
                final ReplyMessage reply = ReplyMessage.newBuilder()
                        .setFromNodeId(nodeId)
                        .setGranted(true)
                        .setTimestamp(replyTs)
                        .build();
                publishMessageSent(nodeId, fromNodeId, "REPLY", replyTs);
                nodeClient.sendReply(fromNodeId, reply);
                LOGGER.info("=== REPLY SENT === node={} to={}", nodeId, fromNodeId);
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

    /**
     * Receives a reply message from a peer and completes the corresponding
     * {@link CompletableFuture} registered in {@link #requestCriticalSection()}.
     *
     * @param fromNodeId identifier of the replying node
     * @param reply      reply payload
     */
    public void receiveReply(final String fromNodeId, final ReplyMessage reply) {
        LOGGER.info("=== receiveReply CALLED === node={} from={} pendingKeys={} futureExists={}",
            nodeId, fromNodeId, pendingReplies.keySet(),
            pendingReplies.get(fromNodeId) != null);
        if (reply.getTimestamp() > 0) {
            clock.update(reply.getTimestamp());
        }
        final CompletableFuture<ReplyMessage> future = pendingReplies.get(fromNodeId);
        if (future != null && !future.isDone()) {
            future.complete(reply);
        }
    }

    private void sleepForCsDuration() {
        final long duration = criticalSectionDurationMillis;
        if (duration <= 0) {
            return;
        }
        try {
            Thread.sleep(duration);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            LOGGER.warn("CS sleep interrupted for node {}", nodeId, ex);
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

    private void publishStateChange(final NodeState from, final NodeState to, final long ts) {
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
         * Sends a request message asynchronously without waiting for a reply.
         *
         * @param targetNodeId   identifier of the target node
         * @param requestMessage request payload
         */
        void sendRequestAsync(String targetNodeId, RequestMessage requestMessage);

        /**
         * Sends a reply message without waiting for a response.
         *
         * @param targetNodeId identifier of the target node
         * @param replyMessage reply payload
         */
        void sendReply(String targetNodeId, ReplyMessage replyMessage);
    }

    /**
     * Abstraction over the fault injection subsystem used to simulate crash,
     * network partition, and latency scenarios for particular nodes.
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

        /**
         * Indicates whether the given node is network-partitioned (isolated).
         * A partitioned node can still run its local algorithm but all
         * messages to and from it are silently dropped at the transport layer.
         *
         * @param nodeId node identifier
         * @return {@code true} if the node is partitioned
         */
        boolean isPartitioned(String nodeId);

        /**
         * Returns the artificial send delay in milliseconds for a node whose
         * outgoing messages should be slowed down to simulate network latency.
         *
         * @param nodeId node identifier
         * @return delay in milliseconds, or {@code 0} if no latency is configured
         */
        long getLatencyMs(String nodeId);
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

