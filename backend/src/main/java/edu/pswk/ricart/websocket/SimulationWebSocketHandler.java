package edu.pswk.ricart.websocket;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.pswk.ricart.api.SimulationController.SimulationSnapshot;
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
 * WebSocket handler responsible for broadcasting simulation events from the
 * backend to all connected frontend clients. The handler maintains a
 * collection of active sessions and sends an initial state snapshot when a
 * new client connects.
 */
public class SimulationWebSocketHandler extends TextWebSocketHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(SimulationWebSocketHandler.class);

    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;
    private final SimulationStateProvider stateProvider;

    /**
     * Creates a new handler instance.
     *
     * @param objectMapper  mapper used to serialise snapshots and events
     * @param stateProvider provider of the current simulation snapshot
     */
    public SimulationWebSocketHandler(
            final ObjectMapper objectMapper,
            final SimulationStateProvider stateProvider
    ) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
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
     * Broadcasts a JSON-formatted event payload to all connected clients.
     *
     * @param jsonPayload event represented as JSON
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
     * Broadcasts the given snapshot as a {@code SNAPSHOT} event to all
     * currently connected WebSocket clients.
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

    /**
     * Serialises a snapshot into the {@code {"type":"SNAPSHOT",...}} envelope
     * that the frontend's {@code ingestEvent} dispatcher expects.
     */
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
     * Provider of a current simulation snapshot to be sent to newly
     * connected WebSocket clients.
     */
    public interface SimulationStateProvider {

        /**
         * Returns the most recent snapshot of the simulation state.
         *
         * @return snapshot instance
         */
        SimulationSnapshot currentSnapshot();
    }
}

