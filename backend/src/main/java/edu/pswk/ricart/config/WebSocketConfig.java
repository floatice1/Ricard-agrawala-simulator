package edu.pswk.ricart.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.pswk.ricart.api.InMemorySimulationOrchestrator;
import edu.pswk.ricart.websocket.SimulationWebSocketHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * Registers the simulation WebSocket handler at {@code /ws/simulation},
 * enabling real-time event broadcast to frontend clients.
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final SimulationWebSocketHandler simulationWebSocketHandler;

    public WebSocketConfig(final SimulationWebSocketHandler simulationWebSocketHandler) {
        this.simulationWebSocketHandler = simulationWebSocketHandler;
    }

    @Override
    public void registerWebSocketHandlers(final WebSocketHandlerRegistry registry) {
        registry.addHandler(simulationWebSocketHandler, "/ws/simulation")
                .setAllowedOrigins("http://localhost:5173");
    }

    @Bean
    public static SimulationWebSocketHandler simulationWebSocketHandler(
            final ObjectMapper objectMapper,
            final InMemorySimulationOrchestrator orchestrator
    ) {
        return new SimulationWebSocketHandler(objectMapper, orchestrator::currentSnapshot);
    }
}
