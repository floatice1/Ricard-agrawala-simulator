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
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Core implementation of the Ricart-Agrawala mutual exclusion algorithm for
 * a single logical node. Coordinates access to the critical section by
 * exchanging REQUEST and REPLY messages with peers, advancing the Lamport
 * clock, and publishing typed domain events through {@link SimulationEventPort}.
 * <p>
 * This class has no knowledge of WebSocket, HTTP, gRPC, or any persistence
 * technology — all infrastructure concerns are hidden behind the three port
 * interfaces injected via constructor.
 * </p>
 */
public final class RicartAgrawalaService {

    private static final Logger LOGGER = LoggerFactory.getLogger(RicartAgrawalaService.class);
    private static final String MDC_NODE_ID = "nodeId";

    private static final long DEFAULT_REPLY_TIMEOUT_MILLIS = TimeUnit.SECONDS.toMillis(5);
    private static final long DEFAULT_CS_DURATION_MILLIS   = TimeUnit.SECONDS.toMillis(5);

    private final String nodeId;
    private final List<Node> peers;
    private final LamportClock clock;
    private final RequestQueue deferredQueue;
    private final ReentrantLock stateLock;
    private final NodeTransport transport;
    private final SimulationEventPort eventPort;
    private final NodeFaultState faultState;
    private volatile long replyTimeoutMillis;
    private volatile long criticalSectionDurationMillis;

    private final ScheduledExecutorService scheduler;
    private final Map<String, CompletableFuture<ReplyMessage>> pendingReplies;
    private NodeState currentState;

    /**
     * Creates an instance with default timeouts.
     *
     * @param localNode  local node descriptor
     * @param peers      list of peers in the algorithm
     * @param clock      Lamport clock instance
     * @param queue      queue for deferred requests
     * @param transport  port for sending REQUEST/REPLY messages
     * @param eventPort  port for publishing domain events
     * @param faultState port for querying the fault state of peers
     */
    public RicartAgrawalaService(
            final Node localNode,
            final List<Node> peers,
            final LamportClock clock,
            final RequestQueue queue,
            final NodeTransport transport,
            final SimulationEventPort eventPort,
            final NodeFaultState faultState
    ) {
        this(localNode, peers, clock, queue, transport, eventPort, faultState,
                DEFAULT_REPLY_TIMEOUT_MILLIS, DEFAULT_CS_DURATION_MILLIS);
    }

    /**
     * Creates an instance with an explicit reply timeout and the default CS duration.
     * Preserved for backward compatibility with existing tests.
     *
     * @param localNode          local node descriptor
     * @param peers              list of peers in the algorithm
     * @param clock              Lamport clock instance
     * @param queue              queue for deferred requests
     * @param transport          port for sending REQUEST/REPLY messages
     * @param eventPort          port for publishing domain events
     * @param faultState         port for querying the fault state of peers
     * @param replyTimeoutMillis timeout for waiting for replies (ms)
     */
    public RicartAgrawalaService(
            final Node localNode,
            final List<Node> peers,
            final LamportClock clock,
            final RequestQueue queue,
            final NodeTransport transport,
            final SimulationEventPort eventPort,
            final NodeFaultState faultState,
            final long replyTimeoutMillis
    ) {
        this(localNode, peers, clock, queue, transport, eventPort, faultState,
                replyTimeoutMillis, DEFAULT_CS_DURATION_MILLIS);
    }

    /**
     * Creates an instance with explicit timeouts. Primarily intended for tests.
     *
     * @param localNode                     local node descriptor
     * @param peers                         list of peers in the algorithm
     * @param clock                         Lamport clock instance
     * @param queue                         queue for deferred requests
     * @param transport                     port for sending REQUEST/REPLY messages
     * @param eventPort                     port for publishing domain events
     * @param faultState                    port for querying the fault state of peers
     * @param replyTimeoutMillis            timeout for waiting for replies (ms)
     * @param criticalSectionDurationMillis how long the node holds the CS before releasing (ms)
     */
    public RicartAgrawalaService(
            final Node localNode,
            final List<Node> peers,
            final LamportClock clock,
            final RequestQueue queue,
            final NodeTransport transport,
            final SimulationEventPort eventPort,
            final NodeFaultState faultState,
            final long replyTimeoutMillis,
            final long criticalSectionDurationMillis
    ) {
        this.nodeId    = Objects.requireNonNull(localNode, "localNode must not be null").nodeId();
        this.peers     = List.copyOf(Objects.requireNonNull(peers, "peers must not be null"));
        this.clock     = Objects.requireNonNull(clock, "clock must not be null");
        this.deferredQueue = Objects.requireNonNull(queue, "queue must not be null");
        this.transport = Objects.requireNonNull(transport, "transport must not be null");
        this.eventPort = Objects.requireNonNull(eventPort, "eventPort must not be null");
        this.faultState = Objects.requireNonNull(faultState, "faultState must not be null");
        this.replyTimeoutMillis = replyTimeoutMillis;
        this.criticalSectionDurationMillis = criticalSectionDurationMillis;
        this.stateLock    = new ReentrantLock();
        this.scheduler    = Executors.newSingleThreadScheduledExecutor();
        this.pendingReplies = new ConcurrentHashMap<>();
        this.currentState = new NodeState.Released("initially released");
    }

    /**
     * Updates the CS hold duration. Takes effect on the next
     * {@link #releaseCriticalSection()} invocation.
     *
     * @param durationMillis new hold duration in milliseconds
     */
    public void setCriticalSectionDurationMillis(final long durationMillis) {
        this.criticalSectionDurationMillis = durationMillis;
    }

    /**
     * Updates the reply timeout. Takes effect on the next
     * {@link #requestCriticalSection()} invocation.
     *
     * @param millis new reply timeout in milliseconds
     */
    public void setReplyTimeoutMillis(final long millis) {
        this.replyTimeoutMillis = millis;
    }

    /**
     * Resets the node to the RELEASED state. Cancels all pending reply futures,
     * clears the deferred-request queue, and resets the internal state machine.
     * Called when a node is administratively recovered from a fault.
     */
    public void reset() {
        stateLock.lock();
        try {
            currentState = new NodeState.Released("recovered");
            deferredQueue.clear();
            pendingReplies.forEach((id, f) -> f.cancel(true));
            pendingReplies.clear();
        } finally {
            stateLock.unlock();
        }
    }

    /**
     * Executes the REQUEST phase and, on success, enters the HELD state.
     * Blocks the calling thread until all non-faulty peers reply or
     * the reply timeout elapses.
     */
    public void requestCriticalSection() {
        withNodeMdc(() -> {
            final long timestamp;

            stateLock.lock();
            try {
                timestamp = clock.tick();
                final NodeState previous = currentState;
                currentState = new NodeState.Wanted(timestamp, "requesting critical section");
                emitStateChanged(previous, currentState, timestamp);
            } finally {
                stateLock.unlock();
            }

            LOGGER.info("=== requestCriticalSection peers={} ===",
                    peers.stream().map(Node::nodeId).toList());

            final Set<String> awaitingReplies = new HashSet<>();
            final Set<CompletableFuture<ReplyMessage>> futures = new HashSet<>();
            for (Node peer : peers) {
                if (faultState.isCrashed(peer.nodeId())) {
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
                emitMessageDispatched(nodeId, targetId, "REQUEST", timestamp);
                transport.sendRequestAsync(targetId, request);
            }

            try {
                CompletableFuture
                        .allOf(futures.toArray(CompletableFuture[]::new))
                        .get(replyTimeoutMillis, TimeUnit.MILLISECONDS);
            } catch (Exception ex) {
                for (String peerId : awaitingReplies) {
                    final CompletableFuture<ReplyMessage> future = pendingReplies.get(peerId);
                    if (future != null && !future.isDone()) {
                        emitRequestTimedOut(nodeId, peerId);
                    }
                }
                LOGGER.warn("Timeout or failure waiting for replies in node {}", nodeId, ex);
            } finally {
                awaitingReplies.forEach(pendingReplies::remove);
            }

            // If a fault was injected while waiting for replies, abort — never enter HELD.
            if (faultState.isCrashed(nodeId)) {
                return;
            }

            stateLock.lock();
            try {
                final NodeState from = currentState;
                final long heldTs = clock.tick();
                currentState = new NodeState.Held(heldTs, "entered critical section");
                emitStateChanged(from, currentState, heldTs);
            } finally {
                stateLock.unlock();
            }

            scheduler.schedule(this::releaseCriticalSection, 0L, TimeUnit.MILLISECONDS);
        });
    }

    /**
     * Simulates working inside the CS for the configured duration, then
     * releases it and sends deferred replies.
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
                emitStateChanged(from, currentState, releaseTs);
                deferred = deferredQueue.drainAll();
            } finally {
                stateLock.unlock();
            }

            deferred.forEach(req -> {
                final String targetId = req.getNodeId();
                final long replyTs = clock.tick();
                final ReplyMessage reply = ReplyMessage.newBuilder()
                        .setFromNodeId(nodeId)
                        .setGranted(true)
                        .setTimestamp(replyTs)
                        .build();
                emitMessageDispatched(nodeId, targetId, "REPLY", replyTs);
                transport.sendReply(targetId, reply);
            });
        });
    }

    /**
     * Applies the Ricart-Agrawala decision rules for an incoming REQUEST.
     * Either replies immediately or defers the request.
     *
     * @param fromNodeId requesting node
     * @param timestamp  Lamport timestamp of the request
     */
    public void handleIncomingRequest(final String fromNodeId, final long timestamp) {
        LOGGER.info("=== handleIncomingRequest CALLED === node={} from={}", nodeId, fromNodeId);
        withNodeMdc(() -> {
            final boolean shouldDefer;
            final RequestMessage request;

            stateLock.lock();
            try {
                clock.update(timestamp);
                final NodeState stateSnapshot = currentState;

                if (faultState.isByzantine(nodeId)) {
                    // Byzantine node replies immediately to every request, violating mutual exclusion
                    shouldDefer = false;
                } else if (stateSnapshot instanceof NodeState.Held) {
                    shouldDefer = true;
                } else if (stateSnapshot instanceof NodeState.Wanted wantedState) {
                    shouldDefer = compareRequest(wantedState.timestamp(), nodeId, timestamp, fromNodeId) < 0;
                } else {
                    shouldDefer = false;
                }

                request = RequestMessage.newBuilder()
                        .setTimestamp(timestamp)
                        .setNodeId(fromNodeId)
                        .build();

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
                emitMessageDispatched(nodeId, fromNodeId, "REPLY", replyTs);
                transport.sendReply(fromNodeId, reply);
                LOGGER.info("=== REPLY SENT === node={} to={}", nodeId, fromNodeId);
            }
        });
    }

    /**
     * Returns a snapshot of the current node state.
     *
     * @return current state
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
     * Receives a reply from a peer and completes the pending future
     * registered in {@link #requestCriticalSection()}.
     *
     * @param fromNodeId replying node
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

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    private void emitStateChanged(final NodeState from, final NodeState to, final long ts) {
        eventPort.onStateChanged(new NodeStateChanged(nodeId, stateName(from), stateName(to), ts));
    }

    private void emitMessageDispatched(final String from, final String to,
                                        final String msgType, final long lamportTs) {
        eventPort.onMessageDispatched(new MessageDispatched(from, to, msgType, lamportTs));
    }

    private void emitRequestTimedOut(final String waitingNode, final String unreachableNode) {
        eventPort.onRequestTimedOut(new RequestTimedOut(waitingNode, unreachableNode));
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

    private int compareRequest(final long tsA, final String nodeA,
                                final long tsB, final String nodeB) {
        if (tsA < tsB) return -1;
        if (tsA > tsB) return  1;
        return nodeA.compareTo(nodeB);
    }

    private String stateName(final NodeState state) {
        if (state instanceof NodeState.Released)    return "RELEASED";
        if (state instanceof NodeState.Wanted)      return "WANTED";
        if (state instanceof NodeState.Held)        return "HELD";
        if (state instanceof NodeState.Crashed)     return "CRASHED";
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
}
