package edu.pswk.ricart.interfaces;

import edu.pswk.ricart.application.SimulationOrchestrator;
import edu.pswk.ricart.application.dto.FaultInjectionCommand;
import edu.pswk.ricart.application.dto.SimulationConfigCommand;
import edu.pswk.ricart.application.dto.SimulationSnapshot;
import edu.pswk.ricart.application.dto.StartSimulationCommand;
import edu.pswk.ricart.infrastructure.persistence.EventLog;
import edu.pswk.ricart.infrastructure.persistence.EventLogRepository;
import edu.pswk.ricart.shared.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Thin REST adapter for the simulation API. Each method validates HTTP input,
 * delegates to {@link SimulationOrchestrator}, and wraps the result in
 * {@link ApiResponse}. No business logic lives here.
 */
@Tag(name = "Simulation", description = "Ricart-Agrawala simulation lifecycle, node control, fault injection, and audit logs")
@RestController
@RequestMapping("/api")
public class SimulationController {

    private final SimulationOrchestrator orchestrator;
    private final EventLogRepository eventLogRepository;

    /**
     * Creates the controller.
     *
     * @param orchestrator       simulation orchestrator
     * @param eventLogRepository repository for audit log queries
     */
    public SimulationController(
            final SimulationOrchestrator orchestrator,
            final EventLogRepository eventLogRepository
    ) {
        this.orchestrator        = Objects.requireNonNull(orchestrator);
        this.eventLogRepository  = Objects.requireNonNull(eventLogRepository);
    }

    /**
     * Returns the current simulation state snapshot.
     */
    @GetMapping("/simulation/state")
    public ResponseEntity<ApiResponse<SimulationSnapshot>> state(
            @RequestParam(name = "requestId", required = false) final String requestId
    ) {
        return ResponseEntity.ok(ApiResponse.of(orchestrator.currentSnapshot(), requestIdOrFallback(requestId)));
    }

    /**
     * Starts a new simulation with the requested number of nodes.
     */
    @PostMapping("/simulation/start")
    public ResponseEntity<ApiResponse<Map<String, Object>>> start(
            @Valid @RequestBody final StartSimulationCommand command,
            @RequestParam(name = "requestId", required = false) final String requestId
    ) {
        orchestrator.startSimulation(command);
        return ResponseEntity.ok(ApiResponse.of(Map.of("status", "started"), requestIdOrFallback(requestId)));
    }

    /**
     * Triggers the REQUEST phase for the given node.
     */
    @PostMapping("/simulation/node/{nodeId}/request-cs")
    public ResponseEntity<ApiResponse<Map<String, Object>>> requestCriticalSection(
            @PathVariable("nodeId") final String nodeId,
            @RequestParam(name = "requestId", required = false) final String requestId
    ) {
        orchestrator.requestCriticalSection(nodeId);
        return ResponseEntity.ok(ApiResponse.of(Map.of("status", "requested"), requestIdOrFallback(requestId)));
    }

    /**
     * Updates runtime simulation configuration.
     */
    @PostMapping("/simulation/config")
    public ResponseEntity<ApiResponse<Map<String, Object>>> configure(
            @Valid @RequestBody final SimulationConfigCommand command,
            @RequestParam(name = "requestId", required = false) final String requestId
    ) {
        orchestrator.configure(command);
        final Map<String, Object> body = command.replyTimeoutMs() > 0
                ? Map.of("status", "configured",
                         "criticalSectionDurationMs", (Object) command.criticalSectionDurationMs(),
                         "replyTimeoutMs", (Object) command.replyTimeoutMs())
                : Map.of("status", "configured",
                         "criticalSectionDurationMs", (Object) command.criticalSectionDurationMs());
        return ResponseEntity.ok(ApiResponse.of(body, requestIdOrFallback(requestId)));
    }

    /**
     * Resets the simulation.
     */
    @PostMapping("/simulation/reset")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reset(
            @RequestParam(name = "requestId", required = false) final String requestId
    ) {
        orchestrator.reset();
        return ResponseEntity.ok(ApiResponse.of(Map.of("status", "reset"), requestIdOrFallback(requestId)));
    }

    /**
     * Recovers a previously faulted node, resetting it to RELEASED state.
     */
    @PostMapping("/simulation/node/{nodeId}/recover")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recoverNode(
            @PathVariable("nodeId") final String nodeId,
            @RequestParam(name = "requestId", required = false) final String requestId
    ) {
        orchestrator.recoverNode(nodeId);
        return ResponseEntity.ok(ApiResponse.of(Map.of("status", "recovered"), requestIdOrFallback(requestId)));
    }

    /**
     * Injects a fault into a node. Admin-only.
     */
    @PostMapping("/admin/fault-inject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> injectFault(
            @Valid @RequestBody final FaultInjectionCommand command,
            @RequestParam(name = "requestId", required = false) final String requestId
    ) {
        orchestrator.injectFault(command);
        return ResponseEntity.ok(ApiResponse.of(Map.of("status", "fault-injected"), requestIdOrFallback(requestId)));
    }

    /**
     * Returns a page of event logs, optionally filtered by node and time range. Admin-only.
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
        final Page<EventLog> page = (nodeId == null || nodeId.isBlank())
                ? eventLogRepository.findAll(pageable)
                : eventLogRepository.findByNodeIdAndOccurredAtBetween(nodeId, from, to, pageable);
        return ResponseEntity.ok(ApiResponse.of(page, requestIdOrFallback(requestId)));
    }

    private String requestIdOrFallback(final String requestId) {
        return Optional.ofNullable(requestId).filter(id -> !id.isBlank()).orElse("N/A");
    }
}
