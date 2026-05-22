package edu.pswk.ricart.application;

import edu.pswk.ricart.application.dto.NodeView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MockitoExtension.class)
public class OrchestratorFaultStateTest {

    @Mock
    private SimulationService orchestrator;

    private ConcurrentHashMap<String, NodeView> nodesMap;
    private ConcurrentHashMap<String, Boolean>  partitionedNodes;
    private ConcurrentHashMap<String, Long>     nodeLatencyMs;
    private ConcurrentHashMap<String, Boolean>  byzantineNodes;
    private AtomicLong                          lamportClock;
    private OrchestratorFaultState              faultState;

    @BeforeEach
    public void setUp() {
        nodesMap        = new ConcurrentHashMap<>();
        partitionedNodes = new ConcurrentHashMap<>();
        nodeLatencyMs   = new ConcurrentHashMap<>();
        byzantineNodes  = new ConcurrentHashMap<>();
        lamportClock    = new AtomicLong(0L);
        faultState = new OrchestratorFaultState(
                nodesMap, partitionedNodes, nodeLatencyMs, byzantineNodes, lamportClock, orchestrator
        );
    }

    @Test
    @DisplayName("isCrashed returns false when node is not in the map")
    public void isCrashedReturnsFalseWhenNodeAbsent() {
        assertFalse(faultState.isCrashed("node1"));
    }

    @Test
    @DisplayName("isCrashed returns true when node state is CRASHED")
    public void isCrashedReturnsTrueForCrashedState() {
        nodesMap.put("node1", new NodeView("node1", "localhost", 9001, "CRASHED", 0L));
        assertTrue(faultState.isCrashed("node1"));
    }

    @Test
    @DisplayName("isCrashed returns true when node state is CASCADE")
    public void isCrashedReturnsTrueForCascadeState() {
        nodesMap.put("node2", new NodeView("node2", "localhost", 9002, "CASCADE", 0L));
        assertTrue(faultState.isCrashed("node2"));
    }

    @Test
    @DisplayName("isCrashed returns false when node state is RELEASED")
    public void isCrashedReturnsFalseForReleasedState() {
        nodesMap.put("node3", new NodeView("node3", "localhost", 9003, "RELEASED", 0L));
        assertFalse(faultState.isCrashed("node3"));
    }

    @Test
    @DisplayName("isPartitioned returns false when node is not partitioned")
    public void isPartitionedReturnsFalseWhenAbsent() {
        assertFalse(faultState.isPartitioned("node1"));
    }

    @Test
    @DisplayName("isPartitioned returns true when node is in the partitioned map")
    public void isPartitionedReturnsTrueWhenPresent() {
        partitionedNodes.put("node1", Boolean.TRUE);
        assertTrue(faultState.isPartitioned("node1"));
    }

    @Test
    @DisplayName("isByzantine returns false when node is not byzantine")
    public void isByzantineReturnsFalseWhenAbsent() {
        assertFalse(faultState.isByzantine("node1"));
    }

    @Test
    @DisplayName("isByzantine returns true when node is in the byzantine map")
    public void isByzantineReturnsTrueWhenPresent() {
        byzantineNodes.put("node1", Boolean.TRUE);
        assertTrue(faultState.isByzantine("node1"));
    }

    @Test
    @DisplayName("getLatencyMs returns 0 when no latency configured")
    public void getLatencyMsReturnsZeroByDefault() {
        assertEquals(0L, faultState.getLatencyMs("node1"));
    }

    @Test
    @DisplayName("getLatencyMs returns the configured value")
    public void getLatencyMsReturnsConfiguredValue() {
        nodeLatencyMs.put("node1", 250L);
        assertEquals(250L, faultState.getLatencyMs("node1"));
    }
}
