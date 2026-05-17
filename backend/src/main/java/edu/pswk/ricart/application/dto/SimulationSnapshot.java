package edu.pswk.ricart.application.dto;

import java.util.List;

/**
 * Complete observable state of the simulation at a single point in time.
 * Returned by the REST API and broadcast to WebSocket clients on connect.
 *
 * @param nodes    current node views
 * @param messages textual descriptions of in-flight messages
 */
public record SimulationSnapshot(List<NodeView> nodes, List<String> messages) {}
