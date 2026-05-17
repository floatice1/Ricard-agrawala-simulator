package edu.pswk.ricart.infrastructure.websocket;

import edu.pswk.ricart.domain.event.MessageDispatched;
import edu.pswk.ricart.domain.event.NodeStateChanged;
import edu.pswk.ricart.domain.event.RequestTimedOut;
import edu.pswk.ricart.domain.port.SimulationEventPort;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Infrastructure adapter that implements {@link SimulationEventPort} by
 * translating typed domain events into JSON strings and broadcasting them
 * to all connected WebSocket clients.
 * <p>
 * This is the only class that knows the wire format of WebSocket messages —
 * the domain package has no knowledge of JSON or WebSocket.
 * </p>
 */
@Component
public class WebSocketEventAdapter implements SimulationEventPort {

    private final SimulationWebSocketHandler wsHandler;

    /**
     * Creates the adapter wired to the WebSocket handler.
     *
     * @param wsHandler handler that maintains active WebSocket sessions
     */
    public WebSocketEventAdapter(final SimulationWebSocketHandler wsHandler) {
        this.wsHandler = Objects.requireNonNull(wsHandler, "wsHandler must not be null");
    }

    @Override
    public void onStateChanged(final NodeStateChanged event) {
        wsHandler.broadcast(
                "{\"type\":\"STATE_CHANGE\",\"nodeId\":\"%s\",\"from\":\"%s\",\"to\":\"%s\",\"timestamp\":%d}"
                        .formatted(event.nodeId(), event.from(), event.to(), event.lamportClock()));
    }

    @Override
    public void onMessageDispatched(final MessageDispatched event) {
        wsHandler.broadcast(
                "{\"type\":\"MESSAGE_SENT\",\"from\":\"%s\",\"to\":\"%s\",\"msgType\":\"%s\",\"lamportTs\":%d}"
                        .formatted(event.from(), event.to(), event.msgType(), event.lamportTs()));
    }

    @Override
    public void onRequestTimedOut(final RequestTimedOut event) {
        wsHandler.broadcast(
                "{\"type\":\"TIMEOUT\",\"waitingNode\":\"%s\",\"crashedNode\":\"%s\"}"
                        .formatted(event.waitingNode(), event.unreachableNode()));
    }
}
