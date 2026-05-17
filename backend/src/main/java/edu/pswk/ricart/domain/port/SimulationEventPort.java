package edu.pswk.ricart.domain.port;

import edu.pswk.ricart.domain.event.MessageDispatched;
import edu.pswk.ricart.domain.event.NodeStateChanged;
import edu.pswk.ricart.domain.event.RequestTimedOut;

/**
 * Port through which the algorithm publishes observable events. The domain
 * emits typed event objects; infrastructure translates them to WebSocket
 * JSON, audit logs, or any other output format without the domain knowing
 * about the target representation.
 */
public interface SimulationEventPort {

    /**
     * Called when a node transitions between protocol states.
     *
     * @param event state-change event
     */
    void onStateChanged(NodeStateChanged event);

    /**
     * Called when a node sends a REQUEST or REPLY message to a peer.
     *
     * @param event message-dispatched event
     */
    void onMessageDispatched(MessageDispatched event);

    /**
     * Called when a reply was not received within the configured timeout.
     *
     * @param event timeout event
     */
    void onRequestTimedOut(RequestTimedOut event);
}
