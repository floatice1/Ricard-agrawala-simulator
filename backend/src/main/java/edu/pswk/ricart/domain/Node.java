package edu.pswk.ricart.domain;

import java.util.Objects;

/**
 * Immutable representation of a node participating in the Ricart-Agrawala
 * mutual exclusion protocol.
 * <p>
 * The record encapsulates the network coordinates of the node as well as its
 * current high-level {@link NodeState}. All fields are required and validated
 * during construction. To reflect a state transition a new {@link Node}
 * instance can be created via {@link #withState(NodeState)}.
 * </p>
 *
 * @param nodeId unique identifier of the node
 * @param host   hostname or IP address used for communication
 * @param port   TCP port on which the node listens
 * @param state  current protocol state of the node
 */
public record Node(String nodeId, String host, int port, NodeState state) {

    private static final int MIN_PORT = 1;
    private static final int MAX_PORT = 65535;

    /**
     * Compact constructor performing validation of all fields.
     *
     * @param nodeId unique identifier of the node
     * @param host   hostname or IP address used for communication
     * @param port   TCP port on which the node listens
     * @param state  current protocol state of the node
     */
    public Node {
        if (nodeId == null || nodeId.isBlank()) {
            throw new IllegalArgumentException("nodeId must not be null or blank");
        }
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("host must not be null or blank");
        }
        if (port < MIN_PORT || port > MAX_PORT) {
            throw new IllegalArgumentException("port must be within valid TCP range");
        }
        state = Objects.requireNonNull(state, "state must not be null");
    }

    /**
     * Creates a new {@link Node} instance with the same identity and network
     * attributes but a different protocol {@link NodeState}.
     *
     * @param newState new state to be associated with the node
     * @return new node instance reflecting the updated state
     */
    public Node withState(final NodeState newState) {
        final NodeState nonNullState = Objects.requireNonNull(newState, "newState must not be null");
        return new Node(nodeId, host, port, nonNullState);
    }
}

