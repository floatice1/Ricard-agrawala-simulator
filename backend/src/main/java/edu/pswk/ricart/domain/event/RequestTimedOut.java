package edu.pswk.ricart.domain.event;

/**
 * Emitted when a node's reply did not arrive within the configured timeout.
 * This does not automatically mark the peer as crashed — that decision
 * belongs to the administrator via explicit fault injection.
 *
 * @param waitingNode     identifier of the node that sent the REQUEST and is still waiting
 * @param unreachableNode identifier of the peer that did not reply in time
 */
public record RequestTimedOut(
        String waitingNode,
        String unreachableNode
) {}
