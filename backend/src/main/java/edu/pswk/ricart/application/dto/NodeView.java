package edu.pswk.ricart.application.dto;

/**
 * Read model for a single node returned by the simulation API.
 *
 * @param id           node identifier
 * @param host         hostname
 * @param port         port number
 * @param state        textual protocol state name
 * @param lamportClock current Lamport clock value
 */
public record NodeView(String id, String host, int port, String state, long lamportClock) {}
