package edu.pswk.ricart.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.pswk.ricart.application.dto.NodeView;
import edu.pswk.ricart.application.dto.SimulationSnapshot;
import edu.pswk.ricart.infrastructure.websocket.SimulationWebSocketHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class SimulationWebSocketHandlerTest {

    @Mock private WebSocketSession session;
    @Mock private ObjectMapper objectMapper;

    private SimulationWebSocketHandler handler;

    private static final SimulationSnapshot EMPTY_SNAPSHOT =
            new SimulationSnapshot(List.of(), List.of());

    @BeforeEach
    public void setUp() throws Exception {
        when(session.getId()).thenReturn("session-1");
        when(objectMapper.writeValueAsString(any())).thenReturn("{\"type\":\"SNAPSHOT\"}");
        handler = new SimulationWebSocketHandler(objectMapper, () -> EMPTY_SNAPSHOT);
    }

    @Test
    @DisplayName("afterConnectionEstablished registers session and sends initial snapshot")
    public void afterConnectionEstablished_registersAndSendsSnapshot() throws Exception {
        handler.afterConnectionEstablished(session);
        verify(session).sendMessage(any(TextMessage.class));
    }

    @Test
    @DisplayName("afterConnectionClosed removes session so broadcast skips it")
    public void afterConnectionClosed_removesSession() throws Exception {
        handler.afterConnectionEstablished(session);
        handler.afterConnectionClosed(session, CloseStatus.NORMAL);

        handler.broadcast("{\"type\":\"test\"}");

        // Only 1 sendMessage: from initial snapshot; broadcast to removed session must not happen
        verify(session, times(1)).sendMessage(any(TextMessage.class));
    }

    @Test
    @DisplayName("broadcast sends to all open sessions")
    public void broadcast_sendsToOpenSessions() throws Exception {
        when(session.isOpen()).thenReturn(true);
        handler.afterConnectionEstablished(session);

        handler.broadcast("{\"type\":\"STATE_CHANGE\"}");

        // 2 calls: initial snapshot + broadcast
        verify(session, times(2)).sendMessage(any(TextMessage.class));
    }

    @Test
    @DisplayName("broadcast skips closed sessions")
    public void broadcast_skipsClosed() throws Exception {
        handler.afterConnectionEstablished(session);
        // Verify initial snapshot was sent
        verify(session, times(1)).sendMessage(any(TextMessage.class));

        // Now mark session as closed and re-stub
        reset(session);
        when(session.isOpen()).thenReturn(false);
        handler.broadcast("{}");

        verify(session, never()).sendMessage(any(TextMessage.class));
    }

    @Test
    @DisplayName("broadcastSnapshot serialises snapshot and sends to open sessions")
    public void broadcastSnapshot_sendsToOpenSessions() throws Exception {
        when(session.isOpen()).thenReturn(true);
        handler.afterConnectionEstablished(session);

        final NodeView node = new NodeView("node1", "localhost", 9001, "RELEASED", 1L);
        handler.broadcastSnapshot(new SimulationSnapshot(List.of(node), List.of()));

        verify(session, times(2)).sendMessage(any(TextMessage.class));
    }
}
