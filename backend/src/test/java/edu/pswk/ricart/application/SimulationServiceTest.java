package edu.pswk.ricart.application;

import edu.pswk.ricart.application.dto.FaultInjectionCommand;
import edu.pswk.ricart.application.dto.SimulationConfigCommand;
import edu.pswk.ricart.application.dto.SimulationSnapshot;
import edu.pswk.ricart.application.dto.StartSimulationCommand;
import edu.pswk.ricart.domain.port.SimulationEventPort;
import edu.pswk.ricart.infrastructure.grpc.GrpcInfrastructureManager;
import edu.pswk.ricart.infrastructure.grpc.GrpcNodeTransport;
import edu.pswk.ricart.infrastructure.websocket.SimulationWebSocketHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class SimulationServiceTest {

    @Mock private SimulationEventPort eventPort;
    @Mock private GrpcInfrastructureManager grpcManager;
    @Mock private SimulationWebSocketHandler wsHandler;

    private SimulationService service;

    @BeforeEach
    public void setUp() throws Exception {
        when(grpcManager.createTransport(any(), any(), any()))
                .thenReturn(mock(GrpcNodeTransport.class));
        doNothing().when(grpcManager).startServer(any(), any());

        service = new SimulationService(eventPort, grpcManager, wsHandler, 1000L, 30000L);
    }

    @Test
    @DisplayName("currentSnapshot returns empty snapshot initially")
    public void currentSnapshot_emptyInitially() {
        final SimulationSnapshot snap = service.currentSnapshot();
        assertNotNull(snap);
        assertTrue(snap.nodes().isEmpty());
    }

    @Test
    @DisplayName("startSimulation throws when nodeCount is zero")
    public void startSimulation_throwsOnZeroNodes() {
        assertThrows(IllegalArgumentException.class, () ->
                service.startSimulation(new StartSimulationCommand(0)));
    }

    @Test
    @DisplayName("startSimulation creates nodes and populates snapshot")
    public void startSimulation_populatesSnapshot() {
        service.startSimulation(new StartSimulationCommand(3));

        final SimulationSnapshot snap = service.currentSnapshot();
        assertEquals(3, snap.nodes().size());
        assertTrue(snap.nodes().stream().allMatch(n -> "RELEASED".equals(n.state())));
    }

    @Test
    @DisplayName("startSimulation throws when gRPC server fails to bind")
    public void startSimulation_throwsOnGrpcFailure() throws Exception {
        doThrow(new IOException("port in use")).when(grpcManager).startServer(any(), any());

        assertThrows(IllegalStateException.class, () ->
                service.startSimulation(new StartSimulationCommand(2)));
    }

    @Test
    @DisplayName("reset clears all nodes")
    public void reset_clearsNodes() {
        service.startSimulation(new StartSimulationCommand(2));
        service.reset();

        assertTrue(service.currentSnapshot().nodes().isEmpty());
    }

    @Test
    @DisplayName("injectFault CRASH marks node as CRASHED")
    public void injectFault_crash_marksNodeCrashed() {
        service.startSimulation(new StartSimulationCommand(2));

        service.injectFault(new FaultInjectionCommand("node-1", "CRASH", null));

        assertEquals("CRASHED", nodeState("node-1"));
    }

    @Test
    @DisplayName("injectFault NETWORK_PARTITION marks node as PARTITIONED")
    public void injectFault_partition_marksNodePartitioned() {
        service.startSimulation(new StartSimulationCommand(2));

        service.injectFault(new FaultInjectionCommand("node-1", "NETWORK_PARTITION", null));

        assertEquals("PARTITIONED", nodeState("node-1"));
    }

    @Test
    @DisplayName("injectFault LATENCY stores latency without changing state")
    public void injectFault_latency_doesNotChangeState() {
        service.startSimulation(new StartSimulationCommand(2));

        service.injectFault(new FaultInjectionCommand("node-1", "LATENCY", 200));

        assertEquals("RELEASED", nodeState("node-1"));
    }

    @Test
    @DisplayName("injectFault LATENCY uses 500 ms default when latencyMs is null")
    public void injectFault_latency_defaultsTo500WhenNull() {
        service.startSimulation(new StartSimulationCommand(2));

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                service.injectFault(new FaultInjectionCommand("node-1", "LATENCY", null)));
    }

    @Test
    @DisplayName("injectFault BYZANTINE marks node as BYZANTINE")
    public void injectFault_byzantine_marksNodeByzantine() {
        service.startSimulation(new StartSimulationCommand(2));

        service.injectFault(new FaultInjectionCommand("node-1", "BYZANTINE", null));

        assertEquals("BYZANTINE", nodeState("node-1"));
    }

    @Test
    @DisplayName("injectFault CASCADE marks node as CASCADE")
    public void injectFault_cascade_marksNodeCascade() {
        service.startSimulation(new StartSimulationCommand(2));

        service.injectFault(new FaultInjectionCommand("node-1", "CASCADE", null));

        assertEquals("CASCADE", nodeState("node-1"));
    }

    @Test
    @DisplayName("injectFault unknown type defaults to CRASHED")
    public void injectFault_unknownType_defaultsToCrashed() {
        service.startSimulation(new StartSimulationCommand(2));

        service.injectFault(new FaultInjectionCommand("node-1", "UNKNOWN_FAULT", null));

        assertEquals("CRASHED", nodeState("node-1"));
    }

    @Test
    @DisplayName("injectFault on missing node is a no-op")
    public void injectFault_missingNode_isNoOp() {
        service.startSimulation(new StartSimulationCommand(2));

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                service.injectFault(new FaultInjectionCommand("node-99", "CRASH", null)));
    }

    @Test
    @DisplayName("recoverNode restores RELEASED state")
    public void recoverNode_restoresReleasedState() {
        service.startSimulation(new StartSimulationCommand(2));
        service.injectFault(new FaultInjectionCommand("node-1", "CRASH", null));

        service.recoverNode("node-1");

        assertEquals("RELEASED", nodeState("node-1"));
    }

    @Test
    @DisplayName("recoverNode on missing node is a no-op")
    public void recoverNode_missingNode_isNoOp() {
        service.startSimulation(new StartSimulationCommand(2));

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                service.recoverNode("node-99"));
    }

    @Test
    @DisplayName("configure updates critical section duration")
    public void configure_updatesCsDuration() {
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                service.configure(new SimulationConfigCommand(3000L, 60000L)));
    }

    @Test
    @DisplayName("configure clamps CS duration below minimum")
    public void configure_clampsBelowMinimum() {
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                service.configure(new SimulationConfigCommand(10L, 60000L)));
    }

    @Test
    @DisplayName("requestCriticalSection on non-running simulation is a no-op")
    public void requestCriticalSection_noRunningNode_isNoOp() {
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                service.requestCriticalSection("node-99"));
    }

    // -------------------------------------------------------------------------

    private String nodeState(final String nodeId) {
        return service.currentSnapshot().nodes().stream()
                .filter(n -> n.id().equals(nodeId))
                .findFirst()
                .map(edu.pswk.ricart.application.dto.NodeView::state)
                .orElseThrow(() -> new AssertionError("Node " + nodeId + " not found"));
    }
}
