package edu.pswk.ricart.domain.event;

/**
 * Emitted when a node sends a REQUEST or REPLY message to a peer.
 *
 * @param from      identifier of the sending node
 * @param to        identifier of the receiving node
 * @param msgType   message type string: "REQUEST" or "REPLY"
 * @param lamportTs Lamport timestamp attached to the message
 */
public record MessageDispatched(
        String from,
        String to,
        String msgType,
        long lamportTs
) {}
