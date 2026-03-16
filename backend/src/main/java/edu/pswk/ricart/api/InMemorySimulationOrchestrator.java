package edu.pswk.ricart.api;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Minimal in-memory implementation of {@link SimulationController.SimulationOrchestrator}
 * used to satisfy Spring dependency injection and allow the backend to start.
 * <p>
 * The full orchestration of nodes, gRPC messaging and fault injection will be
 * implemented in subsequent iterations. For now this implementation keeps a
 * simple snapshot in memory and exposes no-op lifecycle operations.
 * </p>
 */
@Service
public final class InMemorySimulationOrchestrator implements SimulationController.SimulationOrchestrator {

    private static final String DEFAULT_FAULT_TYPE = "NONE";

    private final AtomicReference<SimulationController.SimulationSnapshot> snapshotRef;

    /**
     * Creates a new orchestrator instance with an empty snapshot.
     */
    public InMemorySimulationOrchestrator() {
        this.snapshotRef = new AtomicReference<>(emptySnapshot());
    }

    @Override
    public SimulationController.SimulationSnapshot currentSnapshot() {
        return snapshotRef.get();
    }

    @Override
    public void startSimulation(final int nodeCount) {
        snapshotRef.set(emptySnapshot());
    }

    @Override
    public void requestCriticalSection(final String nodeId) {
        Objects.requireNonNull(nodeId, "nodeId must not be null");
    }

    @Override
    public void reset() {
        snapshotRef.set(emptySnapshot());
    }

    @Override
    public void injectFault(final String nodeId, final String faultType, final Integer latencyMs) {
        Objects.requireNonNull(nodeId, "nodeId must not be null");
        Objects.requireNonNull(faultType, "faultType must not be null");
    }

    private SimulationController.SimulationSnapshot emptySnapshot() {
        return new SimulationController.SimulationSnapshot(List.of(), List.of(DEFAULT_FAULT_TYPE));
    }
}

