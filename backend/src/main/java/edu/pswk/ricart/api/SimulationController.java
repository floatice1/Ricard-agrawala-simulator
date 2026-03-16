package edu.pswk.ricart.api;

import edu.pswk.ricart.algorithm.RicartAgrawalaService;
import edu.pswk.ricart.domain.Node;
import edu.pswk.ricart.domain.NodeState;
import edu.pswk.ricart.persistence.EventLog;
import edu.pswk.ricart.persistence.EventLogRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * REST controller exposing operations for starting, observing and managing
 * Ricart-Agrawala simulations. All endpoints are expected to be protected
 * by JWT as configured in {@code SecurityConfig}.
 */
@RestController
@RequestMapping("/api")
public class SimulationController {

    private final SimulationOrchestrator orchestrator;
    private final EventLogRepository eventLogRepository;

    /**
     * Creates a new controller instance.
     *
     * @param orchestrator       orchestrator coordinating simulation state
     * @param eventLogRepository repository used for log access
     */
    public SimulationController(
            final SimulationOrchestrator orchestrator,
            final EventLogRepository eventLogRepository
    ) {
        this.orchestrator = Objects.requireNonNull(orchestrator, "orchestrator must not be null");
        this.eventLogRepository = Objects.requireNonNull(eventLogRepository, "eventLogRepository must not be null");
    }

    /**
     * Returns the current observable simulation state consisting of nodes and
     * in-flight messages.
     *
     * @return wrapped simulation snapshot
     */
    @GetMapping("/simulation/state")
    public ResponseEntity<ApiResponse<SimulationSnapshot>> state(
            @RequestParam(name = "requestId", required = false) final String requestId
    ) {
        final SimulationSnapshot snapshot = orchestrator.currentSnapshot();
        return ResponseEntity.ok(ApiResponse.of(snapshot, requestIdOrFallback(requestId)));
    }

    /**
     * Starts a new simulation with the requested number of nodes.
     *
     * @param request body containing the desired node count
     * @return empty response wrapper
     */
    @PostMapping("/simulation/start")
    public ResponseEntity<ApiResponse<Map<String, Object>>> start(
            @RequestBody final StartSimulationRequest request,
            @RequestParam(name = "requestId", required = false) final String requestId
    ) {
        orchestrator.startSimulation(request.nodeCount());
        final Map<String, Object> payload = Map.of("status", "started");
        return ResponseEntity.ok(ApiResponse.of(payload, requestIdOrFallback(requestId)));
    }

    /**
     * Triggers Process 1 (requesting the critical section) for the given
     * node identifier.
     *
     * @param nodeId identifier of the node
     * @return acknowledgement wrapper
     */
    @PostMapping("/simulation/node/{nodeId}/request-cs")
    public ResponseEntity<ApiResponse<Map<String, Object>>> requestCriticalSection(
            @PathVariable("nodeId") final String nodeId,
            @RequestParam(name = "requestId", required = false) final String requestId
    ) {
        orchestrator.requestCriticalSection(nodeId);
        final Map<String, Object> payload = Map.of("status", "requested");
        return ResponseEntity.ok(ApiResponse.of(payload, requestIdOrFallback(requestId)));
    }

    /**
     * Updates runtime simulation parameters. Currently supports setting the
     * duration a node spends holding the critical section before releasing.
     *
     * @param request configuration values
     * @return acknowledgement wrapper
     */
    @PostMapping("/simulation/config")
    public ResponseEntity<ApiResponse<Map<String, Object>>> configure(
            @RequestBody final SimulationConfigRequest request,
            @RequestParam(name = "requestId", required = false) final String requestId
    ) {
        orchestrator.configure(request.criticalSectionDurationMs());
        final Map<String, Object> payload = Map.of(
                "status", "configured",
                "criticalSectionDurationMs", request.criticalSectionDurationMs()
        );
        return ResponseEntity.ok(ApiResponse.of(payload, requestIdOrFallback(requestId)));
    }

    /**
     * Resets the simulation state by stopping all activity and clearing
     * internal data structures.
     *
     * @return acknowledgement wrapper
     */
    @PostMapping("/simulation/reset")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reset(
            @RequestParam(name = "requestId", required = false) final String requestId
    ) {
        orchestrator.reset();
        final Map<String, Object> payload = Map.of("status", "reset");
        return ResponseEntity.ok(ApiResponse.of(payload, requestIdOrFallback(requestId)));
    }

    /**
     * Injects a fault into a particular node. Access to this endpoint is
     * restricted to administrative users.
     *
     * @param request fault description
     * @return acknowledgement wrapper
     */
    @PostMapping("/admin/fault-inject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> injectFault(
            @RequestBody final FaultInjectionRequest request,
            @RequestParam(name = "requestId", required = false) final String requestId
    ) {
        orchestrator.injectFault(request.nodeId(), request.faultType(), request.latencyMs());
        final Map<String, Object> payload = Map.of("status", "fault-injected");
        return ResponseEntity.ok(ApiResponse.of(payload, requestIdOrFallback(requestId)));
    }

    /**
     * Returns a page of event logs filtered by node and time range.
     *
     * @param nodeId optional node identifier filter
     * @param from   start timestamp
     * @param to     end timestamp
     * @param pageable paging information
     * @return page of matching events
     */
    @GetMapping("/admin/logs")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Page<EventLog>>> logs(
            @RequestParam(name = "nodeId", required = false) final String nodeId,
            @RequestParam(name = "from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) final Instant from,
            @RequestParam(name = "to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) final Instant to,
            final Pageable pageable,
            @RequestParam(name = "requestId", required = false) final String requestId
    ) {
        final Page<EventLog> page;
        if (nodeId == null || nodeId.isBlank()) {
            page = eventLogRepository.findAll(pageable);
        } else {
            page = eventLogRepository.findByNodeIdAndOccurredAtBetween(nodeId, from, to, pageable);
        }
        return ResponseEntity.ok(ApiResponse.of(page, requestIdOrFallback(requestId)));
    }

    private String requestIdOrFallback(final String requestId) {
        return Optional.ofNullable(requestId).filter(id -> !id.isBlank()).orElse("N/A");
    }

    /**
     * Orchestrator abstraction responsible for managing simulation state and
     * delegating calls to individual {@link RicartAgrawalaService} instances.
     */
    public interface SimulationOrchestrator {

        /**
         * Returns the current simulation snapshot.
         *
         * @return snapshot
         */
        SimulationSnapshot currentSnapshot();

        /**
         * Starts a new simulation.
         *
         * @param nodeCount number of nodes
         */
        void startSimulation(int nodeCount);

        /**
         * Initiates Process 1 for the given node.
         *
         * @param nodeId identifier of the node
         */
        void requestCriticalSection(String nodeId);

        /**
         * Resets the simulation.
         */
        void reset();

        /**
         * Injects a fault into a node.
         *
         * @param nodeId    node identifier
         * @param faultType fault type string
         * @param latencyMs optional latency parameter
         */
        void injectFault(String nodeId, String faultType, Integer latencyMs);

        /**
         * Updates the duration a node holds the critical section before
         * releasing it automatically.
         *
         * @param criticalSectionDurationMs new hold duration in milliseconds
         */
        void configure(long criticalSectionDurationMs);
    }

    /**
     * DTO representing the simulation snapshot returned by the REST API and
     * broadcast to WebSocket clients.
     *
     * @param nodes    list of node views
     * @param messages list of textual message descriptions
     */
    public record SimulationSnapshot(List<NodeView> nodes, List<String> messages) {
    }

    /**
     * View model for a single node.
     *
     * @param id           node identifier
     * @param host         host name
     * @param port         port number
     * @param state        textual state name
     * @param lamportClock current Lamport clock value
     */
    public record NodeView(String id, String host, int port, String state, long lamportClock) {
    }

    /**
     * Request body for starting a simulation.
     *
     * @param nodeCount number of nodes to create
     */
    public record StartSimulationRequest(int nodeCount) {
    }

    /**
     * Request body for injecting faults.
     *
     * @param nodeId    target node identifier
     * @param faultType fault type as a string
     * @param latencyMs optional latency in milliseconds
     */
    public record FaultInjectionRequest(String nodeId, String faultType, Integer latencyMs) {
    }

    /**
     * Request body for updating simulation configuration at runtime.
     *
     * @param criticalSectionDurationMs how long a node stays in HELD before releasing
     */
    public record SimulationConfigRequest(long criticalSectionDurationMs) {
    }
}

