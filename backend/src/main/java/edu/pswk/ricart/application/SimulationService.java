package edu.pswk.ricart.application;

import edu.pswk.ricart.algorithm.RequestQueue;
import edu.pswk.ricart.algorithm.RicartAgrawalaService;
import edu.pswk.ricart.application.dto.FaultInjectionCommand;
import edu.pswk.ricart.application.dto.NodeView;
import edu.pswk.ricart.application.dto.SimulationConfigCommand;
import edu.pswk.ricart.application.dto.SimulationSnapshot;
import edu.pswk.ricart.application.dto.StartSimulationCommand;
import edu.pswk.ricart.domain.LamportClock;
import edu.pswk.ricart.domain.Node;
import edu.pswk.ricart.domain.NodeState;
import edu.pswk.ricart.domain.port.SimulationEventPort;
import edu.pswk.ricart.infrastructure.grpc.GrpcInfrastructureManager;
import edu.pswk.ricart.infrastructure.grpc.GrpcNodeTransport;
import edu.pswk.ricart.infrastructure.grpc.NodeGrpcEndpoint;
import edu.pswk.ricart.infrastructure.websocket.SimulationWebSocketHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import edu.pswk.ricart.domain.event.MessageDispatched;
import edu.pswk.ricart.domain.event.NodeStateChanged;
import edu.pswk.ricart.domain.event.RequestTimedOut;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

/**
 * Application service that manages the full Ricart-Agrawala simulation
 * lifecycle: node creation, algorithm wiring, CS coordination, fault
 * injection, and snapshot broadcasting.
 * <p>
 * Infrastructure concerns (gRPC lifecycle) are delegated to
 * {@link GrpcInfrastructureManager}. Domain events are published through
 * {@link SimulationEventPort}.
 * </p>
 */
@Service
public class SimulationService implements SimulationOrchestrator {

    private static final Logger LOGGER = LoggerFactory.getLogger(SimulationService.class);

    private static final String DEFAULT_HOST    = "localhost";
    private static final int    BASE_PORT       = 9001;
    private static final long   MIN_CS_DURATION = 100L;

    private static final Set<String> FAULT_STATES =
            Set.of("CRASHED", "PARTITIONED", "BYZANTINE", "CASCADE");

    private boolean isFaultState(final String state) {
        return FAULT_STATES.contains(state);
    }

    private final SimulationEventPort eventPort;
    private final GrpcInfrastructureManager grpcManager;
    private final SimulationWebSocketHandler wsHandler;

    private final AtomicLong simVersion = new AtomicLong(0);

    private final AtomicReference<SimulationSnapshot> snapshotRef = new AtomicReference<>(emptySnapshot());
    private final ConcurrentMap<String, NodeView>            nodesMap         = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, RicartAgrawalaService> nodeServices   = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, NodeGrpcEndpoint>    nodeEndpoints    = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Boolean>             partitionedNodes = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Long>                nodeLatencyMs    = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Boolean>             byzantineNodes   = new ConcurrentHashMap<>();
    private final AtomicLong lamportClock = new AtomicLong(0);
    private final AtomicLong csDurationMs;
    private final AtomicLong replyTimeoutMs;
    private final ExecutorService executor = Executors.newCachedThreadPool();

    /**
     * Creates the service with configuration values from {@code application.yml}.
     *
     * @param eventPort              domain event port (provided by WebSocketEventAdapter)
     * @param grpcManager            manages gRPC server/client lifecycle
     * @param wsHandler              WebSocket handler for snapshot broadcasts
     * @param csDurationMsFromConfig initial CS hold duration (ms)
     * @param replyTimeoutMsFromConfig initial reply timeout (ms)
     */
    public SimulationService(
            @Lazy final SimulationEventPort eventPort,
            final GrpcInfrastructureManager grpcManager,
            @Lazy final SimulationWebSocketHandler wsHandler,
            @Value("${simulation.critical-section-duration-ms:5000}") final long csDurationMsFromConfig,
            @Value("${simulation.reply-timeout-ms:30000}") final long replyTimeoutMsFromConfig
    ) {
        this.eventPort     = Objects.requireNonNull(eventPort, "eventPort must not be null");
        this.grpcManager   = Objects.requireNonNull(grpcManager, "grpcManager must not be null");
        this.wsHandler     = Objects.requireNonNull(wsHandler, "wsHandler must not be null");
        this.csDurationMs  = new AtomicLong(csDurationMsFromConfig);
        this.replyTimeoutMs = new AtomicLong(replyTimeoutMsFromConfig);
    }

    @Override
    public SimulationSnapshot currentSnapshot() {
        return snapshotRef.get();
    }

    @Override
    public void startSimulation(final StartSimulationCommand command) {
        final int nodeCount = command.nodeCount();
        if (nodeCount <= 0) {
            throw new IllegalArgumentException("nodeCount must be positive, was: " + nodeCount);
        }

        grpcManager.shutdownAll();
        nodesMap.clear();
        lamportClock.set(0);
        nodeServices.clear();
        nodeEndpoints.clear();
        partitionedNodes.clear();
        nodeLatencyMs.clear();
        byzantineNodes.clear();

        final List<Node> descriptors = IntStream.rangeClosed(1, nodeCount)
                .mapToObj(i -> new Node("node-" + i, DEFAULT_HOST, BASE_PORT + i - 1,
                        new NodeState.Released("initially released")))
                .toList();

        for (Node d : descriptors) {
            nodesMap.put(d.nodeId(),
                    new NodeView(d.nodeId(), d.host(), d.port(), "RELEASED", 0L));
        }

        // Each startSimulation() gets a unique generation; stale wrappedPort instances
        // from previous runs will find simVersion != portVersion and drop their events.
        final long portVersion = simVersion.incrementAndGet();

        // Wrap eventPort so every algorithm state transition also updates nodesMap,
        // unless the node is already in a fault state (CRASHED/PARTITIONED/BYZANTINE/CASCADE).
        final SimulationEventPort wrappedPort = new SimulationEventPort() {
            @Override
            public void onStateChanged(final NodeStateChanged e) {
                if (simVersion.get() != portVersion) return;
                final NodeView existing = nodesMap.get(e.nodeId());
                if (existing != null && !isFaultState(existing.state())) {
                    nodesMap.put(e.nodeId(),
                            new NodeView(existing.id(), existing.host(), existing.port(),
                                    e.to(), e.lamportClock()));
                }
                eventPort.onStateChanged(e);
            }

            @Override
            public void onMessageDispatched(final MessageDispatched e) {
                if (simVersion.get() != portVersion) return;
                eventPort.onMessageDispatched(e);
            }

            @Override
            public void onRequestTimedOut(final RequestTimedOut e) {
                if (simVersion.get() != portVersion) return;
                eventPort.onRequestTimedOut(e);
            }
        };

        for (Node self : descriptors) {
            final List<Node> peers = descriptors.stream()
                    .filter(n -> !n.nodeId().equals(self.nodeId()))
                    .toList();

            final OrchestratorFaultState faultState = new OrchestratorFaultState(
                    nodesMap, partitionedNodes, nodeLatencyMs, byzantineNodes, lamportClock, this);

            final GrpcNodeTransport transport = grpcManager.createTransport(self, peers, faultState);

            final RicartAgrawalaService service = new RicartAgrawalaService(
                    self, peers,
                    new LamportClock(),
                    new RequestQueue(),
                    transport,
                    wrappedPort,
                    faultState,
                    replyTimeoutMs.get(),
                    csDurationMs.get()
            );

            final NodeGrpcEndpoint endpoint = new NodeGrpcEndpoint(service);
            nodeServices.put(self.nodeId(), service);
            nodeEndpoints.put(self.nodeId(), endpoint);
        }

        for (Node node : descriptors) {
            try {
                grpcManager.startServer(node, nodeEndpoints.get(node.nodeId()));
            } catch (IOException ex) {
                throw new IllegalStateException(
                        "Failed to start gRPC server for " + node.nodeId()
                        + " on port " + node.port(), ex);
            }
        }

        final SimulationSnapshot snapshot = buildSnapshot();
        snapshotRef.set(snapshot);
        wsHandler.broadcastSnapshot(snapshot);
    }

    @Override
    public void requestCriticalSection(final String nodeId) {
        Objects.requireNonNull(nodeId, "nodeId must not be null");
        final RicartAgrawalaService service = nodeServices.get(nodeId);
        if (service != null) {
            executor.submit(service::requestCriticalSection);
        }
    }

    @Override
    public void reset() {
        simVersion.incrementAndGet();
        grpcManager.shutdownAll();
        nodesMap.clear();
        lamportClock.set(0);
        nodeServices.clear();
        nodeEndpoints.clear();
        partitionedNodes.clear();
        nodeLatencyMs.clear();
        byzantineNodes.clear();
        final SimulationSnapshot snapshot = emptySnapshot();
        snapshotRef.set(snapshot);
        wsHandler.broadcastSnapshot(snapshot);
    }

    @Override
    public void injectFault(final FaultInjectionCommand command) {
        Objects.requireNonNull(command.nodeId(), "nodeId must not be null");
        Objects.requireNonNull(command.faultType(), "faultType must not be null");

        final NodeView node = nodesMap.get(command.nodeId());
        if (node == null) {
            return;
        }
        final long ts = lamportClock.incrementAndGet();

        switch (command.faultType()) {
            case "CRASH" -> nodesMap.put(command.nodeId(),
                    new NodeView(node.id(), node.host(), node.port(), "CRASHED", ts));
            case "NETWORK_PARTITION" -> {
                partitionedNodes.put(command.nodeId(), Boolean.TRUE);
                nodesMap.put(command.nodeId(),
                        new NodeView(node.id(), node.host(), node.port(), "PARTITIONED", ts));
            }
            case "LATENCY" -> {
                final long ms = (command.latencyMs() != null && command.latencyMs() > 0)
                                ? command.latencyMs() : 500L;
                nodeLatencyMs.put(command.nodeId(), ms);
            }
            case "BYZANTINE" -> {
                byzantineNodes.put(command.nodeId(), Boolean.TRUE);
                nodesMap.put(command.nodeId(),
                        new NodeView(node.id(), node.host(), node.port(), "BYZANTINE", ts));
            }
            case "CASCADE" -> {
                // Mark the target node as CASCADE (distinct from plain CRASH)
                nodesMap.put(command.nodeId(),
                        new NodeView(node.id(), node.host(), node.port(), "CASCADE", ts));
                refreshAndPublishFault(command.nodeId(), "CASCADE");
                // After 1.5 s cascade to all nodes currently in WANTED state
                final String cascadeSource = command.nodeId();
                executor.submit(() -> {
                    try {
                        Thread.sleep(1500L);
                    } catch (final InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                    nodesMap.forEach((id, nv) -> {
                        if ("WANTED".equals(nv.state()) && !id.equals(cascadeSource)) {
                            final long cTs = lamportClock.incrementAndGet();
                            nodesMap.put(id, new NodeView(nv.id(), nv.host(), nv.port(), "CRASHED", cTs));
                            refreshAndPublishFault(id, "CRASH");
                        }
                    });
                });
                return; // refreshAndPublishFault already called above
            }
            default -> {
                LOGGER.warn("Unknown faultType '{}' for node '{}', treating as CRASH",
                        command.faultType(), command.nodeId());
                nodesMap.put(command.nodeId(),
                        new NodeView(node.id(), node.host(), node.port(), "CRASHED", ts));
            }
        }

        refreshAndPublishFault(command.nodeId(), command.faultType());
    }

    @Override
    public void recoverNode(final String nodeId) {
        Objects.requireNonNull(nodeId, "nodeId must not be null");
        final NodeView node = nodesMap.get(nodeId);
        if (node == null) {
            return;
        }
        partitionedNodes.remove(nodeId);
        nodeLatencyMs.remove(nodeId);
        byzantineNodes.remove(nodeId);
        final RicartAgrawalaService svc = nodeServices.get(nodeId);
        if (svc != null) {
            svc.reset();
        }
        final long ts = lamportClock.incrementAndGet();
        nodesMap.put(nodeId, new NodeView(node.id(), node.host(), node.port(), "RELEASED", ts));
        snapshotRef.set(buildSnapshot());
        wsHandler.broadcast(
                "{\"type\":\"FAULT_INJECTED\",\"nodeId\":\"%s\",\"faultType\":\"RECOVERED\"}".formatted(nodeId));
    }

    @Override
    public void configure(final SimulationConfigCommand command) {
        final long clamped = Math.max(command.criticalSectionDurationMs(), MIN_CS_DURATION);
        csDurationMs.set(clamped);
        nodeServices.values().forEach(s -> s.setCriticalSectionDurationMillis(clamped));

        if (command.replyTimeoutMs() > 0) {
            final long timeout = command.replyTimeoutMs();
            replyTimeoutMs.set(timeout);
            nodeServices.values().forEach(s -> s.setReplyTimeoutMillis(timeout));
        }
    }

    // -------------------------------------------------------------------------
    // Package-private: called by OrchestratorFaultState
    // -------------------------------------------------------------------------

    void refreshAndPublishFault(final String nodeId, final String faultType) {
        snapshotRef.set(buildSnapshot());
        wsHandler.broadcast(
                "{\"type\":\"FAULT_INJECTED\",\"nodeId\":\"%s\",\"faultType\":\"%s\"}"
                        .formatted(nodeId, faultType));
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    private SimulationSnapshot buildSnapshot() {
        return new SimulationSnapshot(List.copyOf(nodesMap.values()), List.of());
    }

    private SimulationSnapshot emptySnapshot() {
        return new SimulationSnapshot(new ArrayList<>(), new ArrayList<>());
    }
}
