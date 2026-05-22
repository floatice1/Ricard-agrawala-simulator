package edu.pswk.ricart.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.pswk.ricart.application.SimulationService;
import edu.pswk.ricart.infrastructure.security.JwtService;
import edu.pswk.ricart.infrastructure.websocket.JwtHandshakeInterceptor;
import edu.pswk.ricart.infrastructure.websocket.SimulationWebSocketHandler;
import org.springframework.beans.factory.annotation.Value;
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
    private final JwtService jwtService;
    private final String allowedOrigin;

    public WebSocketConfig(
            final SimulationWebSocketHandler simulationWebSocketHandler,
            final JwtService jwtService,
            @Value("${app.cors.allowed-origin}") final String allowedOrigin
    ) {
        this.simulationWebSocketHandler = simulationWebSocketHandler;
        this.jwtService = jwtService;
        this.allowedOrigin = allowedOrigin;
    }

    @Override
    public void registerWebSocketHandlers(final WebSocketHandlerRegistry registry) {
        registry.addHandler(simulationWebSocketHandler, "/ws/simulation")
                .addInterceptors(new JwtHandshakeInterceptor(jwtService))
                .setAllowedOrigins(allowedOrigin);
    }

    @Bean
    public static SimulationWebSocketHandler simulationWebSocketHandler(
            final ObjectMapper objectMapper,
            final SimulationService orchestrator
    ) {
        return new SimulationWebSocketHandler(objectMapper, orchestrator::currentSnapshot);
    }
}
