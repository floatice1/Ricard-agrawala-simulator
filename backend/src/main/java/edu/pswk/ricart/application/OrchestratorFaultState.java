package edu.pswk.ricart.application;

import edu.pswk.ricart.application.dto.NodeView;
import edu.pswk.ricart.domain.port.NodeFaultState;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Keeps the orchestrator's node-view map in sync with fault state observed
 * by the algorithm. Shared between the orchestrator and each node's transport
 * so that all parties read from the same fault state.
 */
final class OrchestratorFaultState implements NodeFaultState {

    private static final String STATE_CRASHED = "CRASHED";

    private final ConcurrentMap<String, NodeView> nodesMap;
    private final ConcurrentMap<String, Boolean>  partitionedNodes;
    private final ConcurrentMap<String, Long>     nodeLatencyMs;
    private final ConcurrentMap<String, Boolean>  byzantineNodes;
    private final AtomicLong                      lamportClock;
    private final SimulationService               orchestrator;

    OrchestratorFaultState(
            final ConcurrentMap<String, NodeView> nodesMap,
            final ConcurrentMap<String, Boolean>  partitionedNodes,
            final ConcurrentMap<String, Long>     nodeLatencyMs,
            final ConcurrentMap<String, Boolean>  byzantineNodes,
            final AtomicLong                      lamportClock,
            final SimulationService               orchestrator
    ) {
        this.nodesMap        = nodesMap;
        this.partitionedNodes = partitionedNodes;
        this.nodeLatencyMs   = nodeLatencyMs;
        this.byzantineNodes  = byzantineNodes;
        this.lamportClock    = lamportClock;
        this.orchestrator    = orchestrator;
    }

    @Override
    public boolean isCrashed(final String nodeId) {
        final NodeView view = nodesMap.get(nodeId);
        return view != null && (STATE_CRASHED.equals(view.state()) || "CASCADE".equals(view.state()));
    }

    @Override
    public void markCrashed(final String nodeId) {
        final NodeView existing = nodesMap.get(nodeId);
        if (existing == null) {
            return;
        }
        final long ts = lamportClock.incrementAndGet();
        nodesMap.put(nodeId, new NodeView(existing.id(), existing.host(), existing.port(), STATE_CRASHED, ts));
        orchestrator.refreshAndPublishFault(nodeId, "CRASH");
    }

    @Override
    public boolean isPartitioned(final String nodeId) {
        return partitionedNodes.containsKey(nodeId);
    }

    @Override
    public long getLatencyMs(final String nodeId) {
        return nodeLatencyMs.getOrDefault(nodeId, 0L);
    }

    @Override
    public boolean isByzantine(final String nodeId) {
        return byzantineNodes.containsKey(nodeId);
    }
}
