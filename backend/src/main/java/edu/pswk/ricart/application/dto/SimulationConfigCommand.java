package edu.pswk.ricart.application.dto;

/**
 * Command to update simulation runtime parameters.
 *
 * @param criticalSectionDurationMs how long a node stays in the HELD state before
 *                                  automatically releasing the critical section (ms)
 * @param replyTimeoutMs            maximum wait for a peer REPLY before treating the peer
 *                                  as crashed; 0 means "leave current value unchanged" (ms)
 */
public record SimulationConfigCommand(long criticalSectionDurationMs, long replyTimeoutMs) {}
