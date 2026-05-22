package edu.pswk.ricart.interfaces;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.pswk.ricart.application.SimulationOrchestrator;
import edu.pswk.ricart.application.dto.NodeView;
import edu.pswk.ricart.application.dto.SimulationSnapshot;
import edu.pswk.ricart.infrastructure.persistence.EventLogRepository;
import edu.pswk.ricart.shared.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
public class SimulationControllerTest {

    @Mock private SimulationOrchestrator orchestrator;
    @Mock private EventLogRepository eventLogRepository;

    private MockMvc mockMvc;

    @BeforeEach
    public void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new SimulationController(orchestrator, eventLogRepository))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /api/simulation/state returns 200 with snapshot")
    public void state_returns200() throws Exception {
        final NodeView node = new NodeView("node1", "localhost", 9001, "RELEASED", 0L);
        final SimulationSnapshot snapshot = new SimulationSnapshot(List.of(node), List.of());
        when(orchestrator.currentSnapshot()).thenReturn(snapshot);

        mockMvc.perform(get("/api/simulation/state"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("POST /api/simulation/start returns 200 on success")
    public void start_returns200() throws Exception {
        doNothing().when(orchestrator).startSimulation(any());

        mockMvc.perform(post("/api/simulation/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nodeCount":3}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("started"));
    }

    @Test
    @DisplayName("POST /api/simulation/start returns 400 when nodeCount is below minimum")
    public void start_returns400_whenNodeCountTooLow() throws Exception {
        mockMvc.perform(post("/api/simulation/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nodeCount":1}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("POST /api/simulation/reset returns 200")
    public void reset_returns200() throws Exception {
        doNothing().when(orchestrator).reset();

        mockMvc.perform(post("/api/simulation/reset"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("reset"));
    }

    @Test
    @DisplayName("POST /api/simulation/node/{nodeId}/request-cs returns 200")
    public void requestCs_returns200() throws Exception {
        doNothing().when(orchestrator).requestCriticalSection("node1");

        mockMvc.perform(post("/api/simulation/node/node1/request-cs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("requested"));
    }

    @Test
    @DisplayName("POST /api/simulation/node/{nodeId}/recover returns 200")
    public void recover_returns200() throws Exception {
        doNothing().when(orchestrator).recoverNode("node2");

        mockMvc.perform(post("/api/simulation/node/node2/recover"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("recovered"));
    }

    @Test
    @DisplayName("POST /api/simulation/config returns 200 with configured status")
    public void configure_returns200() throws Exception {
        doNothing().when(orchestrator).configure(any());

        mockMvc.perform(post("/api/simulation/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"criticalSectionDurationMs":3000,"replyTimeoutMs":60000}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("configured"));
    }

    @Test
    @DisplayName("POST /api/simulation/start returns 500 when orchestrator throws")
    public void start_returns500_whenOrchestratorThrows() throws Exception {
        doThrow(new RuntimeException("grpc error")).when(orchestrator).startSimulation(any());

        mockMvc.perform(post("/api/simulation/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nodeCount":3}
                                """))
                .andExpect(status().isInternalServerError());
    }
}
