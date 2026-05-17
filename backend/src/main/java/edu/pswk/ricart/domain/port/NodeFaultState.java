package edu.pswk.ricart.domain.port;

/**
 * Read-only view of the fault state that the algorithm needs to check
 * before sending messages. Infrastructure maintains the actual state;
 * the domain only queries it through this interface.
 */
public interface NodeFaultState {

    /**
     * Returns {@code true} if the given node is considered crashed and
     * should be skipped when broadcasting REQUEST messages.
     *
     * @param nodeId node identifier
     * @return {@code true} if crashed
     */
    boolean isCrashed(String nodeId);

    /**
     * Marks a node as crashed (called when a reply timeout expires and
     * the algorithm decides to treat the peer as dead).
     *
     * @param nodeId node identifier
     */
    void markCrashed(String nodeId);

    /**
     * Returns {@code true} if the node is network-partitioned. Messages
     * to/from a partitioned node are dropped at the transport layer.
     *
     * @param nodeId node identifier
     * @return {@code true} if partitioned
     */
    boolean isPartitioned(String nodeId);

    /**
     * Returns the artificial send-delay in milliseconds for a node that
     * has latency fault injection active.
     *
     * @param nodeId node identifier
     * @return delay in milliseconds, or {@code 0} if no latency is configured
     */
    long getLatencyMs(String nodeId);

    /**
     * Returns {@code true} if the node is in Byzantine mode. A Byzantine node
     * immediately replies to every incoming REQUEST without enforcing mutual
     * exclusion, simulating a faulty/malicious process.
     *
     * @param nodeId node identifier
     * @return {@code true} if Byzantine
     */
    boolean isByzantine(String nodeId);
}
