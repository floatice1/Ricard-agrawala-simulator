package edu.pswk.ricart.application.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Command to start a new simulation with the given number of nodes.
 *
 * @param nodeCount number of nodes to create (2–10)
 */
public record StartSimulationCommand(
        @Min(2) @Max(10) int nodeCount
) {}
