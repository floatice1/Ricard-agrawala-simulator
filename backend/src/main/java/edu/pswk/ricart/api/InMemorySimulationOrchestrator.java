package edu.pswk.ricart.api;

import edu.pswk.ricart.algorithm.GrpcNodeClient;
import edu.pswk.ricart.algorithm.InMemoryNodeService;
import edu.pswk.ricart.algorithm.NodeGrpcServer;
import edu.pswk.ricart.algorithm.RequestQueue;
import edu.pswk.ricart.algorithm.RicartAgrawalaService;
import edu.pswk.ricart.domain.LamportClock;
import edu.pswk.ricart.domain.Node;
import edu.pswk.ricart.domain.NodeState;
import edu.pswk.ricart.websocket.SimulationWebSocketHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

/**
 * In-memory implementation of {@link SimulationController.SimulationOrchestrator}.
 * <p>
 * Manages the full simulation lifecycle including the Ricart-Agrawala critical
 * section protocol. Because the gRPC transport layer is not yet wired up, each
 * node's state is held in a {@link ConcurrentHashMap} and peer REQUEST/REPLY
 * exchanges are simulated synchronously in a background thread. Every state
 * transition is broadcast to frontend clients via {@link SimulationWebSocketHandler}.
 * </p>
 * <p>
 * The WebSocket handler is injected with {@code @Lazy} to break the circular
 * dependency that would otherwise arise because {@code WebSocketConfig} creates
 * the handler bean using this orchestrator as a constructor argument.
 * </p>
 */
@Service
public final class InMemorySimulationOrchestrator implements SimulationController.SimulationOrchestrator {

    private static final Logger LOGGER = LoggerFactory.getLogger(InMemorySimulationOrchestrator.class);

    private static final String STATE_RELEASED    = "RELEASED";
    private static final String STATE_WANTED      = "WANTED";
    private static final String STATE_HELD        = "HELD";
    private static final String STATE_CRASHED     = "CRASHED";
    private static final String STATE_PARTITIONED = "PARTITIONED";

    private static final String DEFAULT_HOST = "localhost";
    private static final int BASE_PORT = 9001;
    private static final long MIN_CS_DURATION_MS = 100L;
    private static final long DEFAULT_REPLY_TIMEOUT_MS = 30_000L;

    private final AtomicReference<SimulationController.SimulationSnapshot> snapshotRef;
    private final ConcurrentMap<String, SimulationController.NodeView> nodesMap;
    private final AtomicLong lamportClock;
    private final AtomicLong csDurationMs;
    private final AtomicLong replyTimeoutMs;
    private final ExecutorService executor;
    private final ConcurrentMap<String, RicartAgrawalaService> nodeServices;
    private final ConcurrentMap<String, InMemoryNodeService> nodeEndpoints;
    private final ConcurrentMap<String, NodeGrpcServer> grpcServers;
    private final ConcurrentMap<String, GrpcNodeClient> grpcClients;
    private final SimulationWebSocketHandler wsHandler;

    private final ConcurrentMap<String, Boolean> partitionedNodes = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Long>    nodeLatencyMs    = new ConcurrentHashMap<>();

    /**
     * Creates a new orchestrator instance with an empty initial state.
     *
     * @param wsHandler              WebSocket handler used to broadcast events
     *                               (injected lazily to avoid a circular Spring bean dependency)
     * @param csDurationMsFromConfig initial CS hold duration from {@code application.yml}
     */
    public InMemorySimulationOrchestrator(
            @Lazy final SimulationWebSocketHandler wsHandler,
            @Value("${simulation.critical-section-duration-ms:5000}") final long csDurationMsFromConfig,
            @Value("${simulation.reply-timeout-ms:30000}") final long replyTimeoutMsFromConfig
    ) {
        this.wsHandler = Objects.requireNonNull(wsHandler, "wsHandler must not be null");
        this.snapshotRef = new AtomicReference<>(emptySnapshot());
        this.nodesMap = new ConcurrentHashMap<>();
        this.lamportClock = new AtomicLong(0);
        this.csDurationMs = new AtomicLong(csDurationMsFromConfig);
        this.replyTimeoutMs = new AtomicLong(replyTimeoutMsFromConfig);
        this.executor = Executors.newCachedThreadPool();
        this.nodeServices = new ConcurrentHashMap<>();
        this.nodeEndpoints = new ConcurrentHashMap<>();
        this.grpcServers = new ConcurrentHashMap<>();
        this.grpcClients = new ConcurrentHashMap<>();
    }

    @Override
    public SimulationController.SimulationSnapshot currentSnapshot() {
        return snapshotRef.get();
    }

    @Override
    public void startSimulation(final int nodeCount) {
        if (nodeCount <= 0) {
            throw new IllegalArgumentException("nodeCount must be positive, was: " + nodeCount);
        }
        shutdownGrpcResources();
        nodesMap.clear();
        lamportClock.set(0);
        nodeServices.clear();
        nodeEndpoints.clear();
        partitionedNodes.clear();
        nodeLatencyMs.clear();

        // Create logical node descriptors
        final List<Node> descriptors = IntStream.rangeClosed(1, nodeCount)
                .mapToObj(i -> new Node(
                        "node-" + i,
                        DEFAULT_HOST,
                        BASE_PORT + i - 1,
                        new NodeState.Released("initially released")))
                .toList();

        // Pre-populate NodeView map for initial snapshot
        for (Node d : descriptors) {
            final SimulationController.NodeView view = new SimulationController.NodeView(
                    d.nodeId(), d.host(), d.port(), STATE_RELEASED, 0L);
            nodesMap.put(d.nodeId(), view);
        }

        // Loop 1: create GrpcNodeClient + RicartAgrawalaService + InMemoryNodeService per node
        for (Node self : descriptors) {
            final List<Node> peers = descriptors.stream()
                    .filter(n -> !n.nodeId().equals(self.nodeId()))
                    .toList();

            // One shared fault-service instance per node so both GrpcNodeClient
            // and RicartAgrawalaService read from the same orchestrator state.
            final OrchestratorFaultInjectionService faultSvc = new OrchestratorFaultInjectionService();

            final GrpcNodeClient client = new GrpcNodeClient(self, peers, faultSvc);
            grpcClients.put(self.nodeId(), client);

            final RicartAgrawalaService service = new RicartAgrawalaService(
                    self,
                    peers,
                    new LamportClock(),
                    new RequestQueue(),
                    client,
                    wsHandler::broadcast,
                    faultSvc,
                    replyTimeoutMs.get(),
                    csDurationMs.get()
            );

            final InMemoryNodeService endpoint = new InMemoryNodeService(service);
            nodeServices.put(self.nodeId(), service);
            nodeEndpoints.put(self.nodeId(), endpoint);
        }

        // Loop 2: start one gRPC server per node (all services and endpoints ready by now)
        for (Node node : descriptors) {
            final NodeGrpcServer grpcServer =
                    new NodeGrpcServer(nodeEndpoints.get(node.nodeId()), node.port());
            try {
                grpcServer.start();
            } catch (IOException ex) {
                throw new IllegalStateException(
                        "Failed to start gRPC server for " + node.nodeId()
                        + " on port " + node.port(), ex);
            }
            grpcServers.put(node.nodeId(), grpcServer);
        }

        final SimulationController.SimulationSnapshot snapshot = buildSnapshot();
        snapshotRef.set(snapshot);
        wsHandler.broadcastSnapshot(snapshot);
    }

    /**
     * Triggers the REQUEST phase of the Ricart-Agrawala algorithm for the
     * given node. The sequence runs asynchronously so the HTTP thread returns
     * immediately while the events stream via WebSocket:
     * RELEASED → WANTED → (REQUEST/REPLY exchange) → HELD → RELEASED.
     *
     * @param nodeId identifier of the node that wants to enter the critical section
     */
    @Override
    public void requestCriticalSection(final String nodeId) {
        Objects.requireNonNull(nodeId, "nodeId must not be null");
        final RicartAgrawalaService service = nodeServices.get(nodeId);
        if (service == null) {
            return;
        }
        executor.submit(service::requestCriticalSection);
    }

    @Override
    public void reset() {
        shutdownGrpcResources();
        nodesMap.clear();
        lamportClock.set(0);
        nodeServices.clear();
        nodeEndpoints.clear();
        partitionedNodes.clear();
        nodeLatencyMs.clear();
        final SimulationController.SimulationSnapshot snapshot = emptySnapshot();
        snapshotRef.set(snapshot);
        wsHandler.broadcastSnapshot(snapshot);
    }

    /**
     * Updates the critical section hold duration used by all subsequent
     * {@link #requestCriticalSection(String)} calls. The change takes effect
     * immediately for new requests; already-scheduled releases are unaffected.
     *
     * @param criticalSectionDurationMs new hold duration in milliseconds (minimum 100 ms)
     */
    @Override
    public void configure(final long criticalSectionDurationMs) {
        final long clamped = Math.max(criticalSectionDurationMs, MIN_CS_DURATION_MS);
        csDurationMs.set(clamped);
        nodeServices.values().forEach(s -> s.setCriticalSectionDurationMillis(clamped));
    }

    @Override
    public void injectFault(final String nodeId, final String faultType, final Integer latencyMs) {
        Objects.requireNonNull(nodeId, "nodeId must not be null");
        Objects.requireNonNull(faultType, "faultType must not be null");

        final SimulationController.NodeView node = nodesMap.get(nodeId);
        if (node == null) {
            return;
        }
        final long ts = lamportClock.incrementAndGet();

        switch (faultType) {
            case "CRASH" -> {
                final SimulationController.NodeView crashed =
                        new SimulationController.NodeView(node.id(), node.host(), node.port(), STATE_CRASHED, ts);
                nodesMap.put(nodeId, crashed);
            }
            case "NETWORK_PARTITION" -> {
                partitionedNodes.put(nodeId, Boolean.TRUE);
                final SimulationController.NodeView partitioned =
                        new SimulationController.NodeView(node.id(), node.host(), node.port(), STATE_PARTITIONED, ts);
                nodesMap.put(nodeId, partitioned);
            }
            case "LATENCY" -> {
                final long ms = (latencyMs != null && latencyMs > 0) ? latencyMs : 500L;
                nodeLatencyMs.put(nodeId, ms);
                // Node state is unchanged — the node is still alive, only slow
            }
            default -> {
                LOGGER.warn("Unknown faultType '{}' for node '{}', treating as CRASH", faultType, nodeId);
                final SimulationController.NodeView crashed =
                        new SimulationController.NodeView(node.id(), node.host(), node.port(), STATE_CRASHED, ts);
                nodesMap.put(nodeId, crashed);
            }
        }

        refreshSnapshot();
        wsHandler.broadcast(faultEvent(nodeId, faultType));
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private void refreshSnapshot() {
        snapshotRef.set(buildSnapshot());
    }

    private SimulationController.SimulationSnapshot buildSnapshot() {
        return new SimulationController.SimulationSnapshot(List.copyOf(nodesMap.values()), List.of());
    }

    private SimulationController.SimulationSnapshot emptySnapshot() {
        return new SimulationController.SimulationSnapshot(new ArrayList<>(), new ArrayList<>());
    }

    private String stateChangeEvent(final String nodeId, final String from, final String to, final long ts) {
        return "{\"type\":\"STATE_CHANGE\",\"nodeId\":\"%s\",\"from\":\"%s\",\"to\":\"%s\",\"timestamp\":%d}"
                .formatted(nodeId, from, to, ts);
    }

    private String messageSentEvent(final String from, final String to, final String msgType, final long ts) {
        return "{\"type\":\"MESSAGE_SENT\",\"from\":\"%s\",\"to\":\"%s\",\"msgType\":\"%s\",\"lamportTs\":%d}"
                .formatted(from, to, msgType, ts);
    }

    private String faultEvent(final String nodeId, final String faultType) {
        return "{\"type\":\"FAULT_INJECTED\",\"nodeId\":\"%s\",\"faultType\":\"%s\"}"
                .formatted(nodeId, faultType);
    }

    private void shutdownGrpcResources() {
        grpcServers.values().forEach(NodeGrpcServer::shutdown);
        grpcServers.clear();
        grpcClients.values().forEach(GrpcNodeClient::shutdown);
        grpcClients.clear();
    }

    /**
     * Fault injection adapter that keeps the orchestrator's node views in
     * sync with the logical fault state observed by the algorithm.
     * Supports crash, network partition, and latency fault types.
     */
    private final class OrchestratorFaultInjectionService implements RicartAgrawalaService.FaultInjectionService {

        @Override
        public boolean isCrashed(final String nodeId) {
            final SimulationController.NodeView view = nodesMap.get(nodeId);
            return view != null && STATE_CRASHED.equals(view.state());
        }

        @Override
        public void markCrashed(final String nodeId) {
            final SimulationController.NodeView existing = nodesMap.get(nodeId);
            if (existing == null) {
                return;
            }
            final long ts = lamportClock.incrementAndGet();
            final SimulationController.NodeView crashed =
                    new SimulationController.NodeView(existing.id(), existing.host(), existing.port(), STATE_CRASHED, ts);
            nodesMap.put(nodeId, crashed);
            refreshSnapshot();
            wsHandler.broadcast(faultEvent(nodeId, "CRASH"));
        }

        @Override
        public boolean isPartitioned(final String nodeId) {
            return partitionedNodes.containsKey(nodeId);
        }

        @Override
        public long getLatencyMs(final String nodeId) {
            return nodeLatencyMs.getOrDefault(nodeId, 0L);
        }
    }
}

