package edu.pswk.ricart.application.dto;

/**
 * Command to inject a fault into a specific node.
 *
 * @param nodeId    identifier of the target node
 * @param faultType fault type: "CRASH", "NETWORK_PARTITION", or "LATENCY"
 * @param latencyMs artificial send delay in milliseconds (only used for LATENCY faults)
 */
public record FaultInjectionCommand(String nodeId, String faultType, Integer latencyMs) {}
