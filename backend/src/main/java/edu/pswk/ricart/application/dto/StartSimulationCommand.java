package edu.pswk.ricart.application.dto;

/**
 * Command to start a new simulation with the given number of nodes.
 *
 * @param nodeCount number of nodes to create (must be positive)
 */
public record StartSimulationCommand(int nodeCount) {}
