package edu.pswk.ricart.domain.event;

/**
 * Emitted when a node transitions between protocol states
 * (RELEASED → WANTED → HELD → RELEASED, or any crash/partition transition).
 *
 * @param nodeId       identifier of the node whose state changed
 * @param from         name of the previous state
 * @param to           name of the new state
 * @param lamportClock Lamport clock value at the moment of transition
 */
public record NodeStateChanged(
        String nodeId,
        String from,
        String to,
        long lamportClock
) {}
