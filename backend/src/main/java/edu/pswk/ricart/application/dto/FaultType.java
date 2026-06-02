package edu.pswk.ricart.application.dto;

/**
 * Fault types that can be injected into a simulation node.
 */
public enum FaultType {
    CRASH,
    NETWORK_PARTITION,
    LATENCY,
    BYZANTINE,
    CASCADE
}
