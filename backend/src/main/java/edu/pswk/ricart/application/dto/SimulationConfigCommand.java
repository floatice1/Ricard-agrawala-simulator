package edu.pswk.ricart.application.dto;

import jakarta.validation.constraints.Min;

/**
 * Command to update simulation runtime parameters.
 *
 * @param criticalSectionDurationMs how long a node stays in the HELD state before
 *                                  automatically releasing the critical section (ms)
 * @param replyTimeoutMs            maximum wait for a peer REPLY before treating the peer
 *                                  as crashed; 0 means "leave current value unchanged" (ms)
 */
public record SimulationConfigCommand(
        @Min(100) long criticalSectionDurationMs,
        long replyTimeoutMs
) {}
