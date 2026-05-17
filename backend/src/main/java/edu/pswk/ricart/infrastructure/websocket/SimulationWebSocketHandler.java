package edu.pswk.ricart.infrastructure.websocket;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.pswk.ricart.application.dto.SimulationSnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WebSocket handler that broadcasts simulation events to all connected
 * frontend clients. Sends an initial {@code SNAPSHOT} when a new client
 * connects so the UI is immediately up-to-date.
 */
public class SimulationWebSocketHandler extends TextWebSocketHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(SimulationWebSocketHandler.class);

    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;
    private final SimulationStateProvider stateProvider;

    /**
     * Creates a new handler instance.
     *
     * @param objectMapper  mapper used to serialise snapshots
     * @param stateProvider provider of the current simulation snapshot for new connections
     */
    public SimulationWebSocketHandler(
            final ObjectMapper objectMapper,
            final SimulationStateProvider stateProvider
    ) {
        this.objectMapper  = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.stateProvider = Objects.requireNonNull(stateProvider, "stateProvider must not be null");
    }

    @Override
    public void afterConnectionEstablished(final WebSocketSession session) throws Exception {
        sessions.put(session.getId(), session);
        sendSnapshot(session);
    }

    @Override
    public void afterConnectionClosed(final WebSocketSession session, final CloseStatus status) {
        sessions.remove(session.getId());
    }

    /**
     * Broadcasts a pre-formatted JSON event to all connected clients.
     *
     * @param jsonPayload event as JSON string
     */
    public void broadcast(final String jsonPayload) {
        final TextMessage message = new TextMessage(jsonPayload);
        sessions.values().forEach(session -> {
            if (session.isOpen()) {
                synchronized (session) {
                    try {
                        session.sendMessage(message);
                    } catch (IOException ex) {
                        LOGGER.warn("Failed to send WebSocket message to session {}", session.getId(), ex);
                    }
                }
            }
        });
    }

    /**
     * Broadcasts the given snapshot as a {@code SNAPSHOT} event to all clients.
     *
     * @param snapshot simulation state to push
     */
    public void broadcastSnapshot(final SimulationSnapshot snapshot) {
        broadcast(toSnapshotEventJson(snapshot));
    }

    private void sendSnapshot(final WebSocketSession session) throws IOException {
        final SimulationSnapshot snapshot = stateProvider.currentSnapshot();
        session.sendMessage(new TextMessage(toSnapshotEventJson(snapshot)));
    }

    private String toSnapshotEventJson(final SimulationSnapshot snapshot) {
        try {
            final Map<String, Object> event = new LinkedHashMap<>();
            event.put("type", "SNAPSHOT");
            event.put("nodes", snapshot.nodes());
            event.put("messages", snapshot.messages());
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialise snapshot event", ex);
        }
    }

    /**
     * Callback interface that provides the current simulation snapshot for
     * newly connected clients.
     */
    public interface SimulationStateProvider {

        /**
         * Returns the most recent simulation snapshot.
         *
         * @return current snapshot
         */
        SimulationSnapshot currentSnapshot();
    }
}
