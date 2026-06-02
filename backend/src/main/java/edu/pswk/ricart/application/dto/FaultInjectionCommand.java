package edu.pswk.ricart.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Command to inject a fault into a specific node.
 *
 * @param nodeId    identifier of the target node
 * @param faultType type of fault to inject
 * @param latencyMs artificial send delay in milliseconds (only used for LATENCY faults)
 */
public record FaultInjectionCommand(
        @NotBlank String nodeId,
        @NotNull FaultType faultType,
        @Positive Integer latencyMs
) {}
