package edu.pswk.ricart.websocket;

import edu.pswk.ricart.domain.event.MessageDispatched;
import edu.pswk.ricart.domain.event.NodeStateChanged;
import edu.pswk.ricart.domain.event.RequestTimedOut;
import edu.pswk.ricart.infrastructure.websocket.SimulationWebSocketHandler;
import edu.pswk.ricart.infrastructure.websocket.WebSocketEventAdapter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
public class WebSocketEventAdapterTest {

    @Mock private SimulationWebSocketHandler wsHandler;

    private WebSocketEventAdapter adapter;

    @BeforeEach
    public void setUp() {
        adapter = new WebSocketEventAdapter(wsHandler);
    }

    @Test
    @DisplayName("onStateChanged broadcasts STATE_CHANGE message")
    public void onStateChanged_broadcastsMessage() {
        adapter.onStateChanged(new NodeStateChanged("node-1", "RELEASED", "WANTED", 5L));

        verify(wsHandler).broadcast(contains("STATE_CHANGE"));
        verify(wsHandler).broadcast(contains("node-1"));
    }

    @Test
    @DisplayName("onMessageDispatched broadcasts MESSAGE_SENT message")
    public void onMessageDispatched_broadcastsMessage() {
        adapter.onMessageDispatched(new MessageDispatched("node-1", "node-2", "REQUEST", 10L));

        verify(wsHandler).broadcast(contains("MESSAGE_SENT"));
        verify(wsHandler).broadcast(contains("node-1"));
    }

    @Test
    @DisplayName("onRequestTimedOut broadcasts TIMEOUT message")
    public void onRequestTimedOut_broadcastsMessage() {
        adapter.onRequestTimedOut(new RequestTimedOut("node-1", "node-2"));

        verify(wsHandler).broadcast(contains("TIMEOUT"));
        verify(wsHandler).broadcast(contains("node-1"));
    }
}
