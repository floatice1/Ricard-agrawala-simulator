package edu.pswk.ricart.algorithm;

import java.util.Objects;

/**
 * In-memory representation of a node endpoint that receives REQUEST
 * messages from peers and delegates them to a local
 * {@link RicartAgrawalaService} instance.
 */
public final class InMemoryNodeService {

    private final RicartAgrawalaService ricartService;

    /**
     * Creates a new in-memory node service bound to the given algorithm
     * instance.
     *
     * @param ricartService local Ricart-Agrawala service
     */
    public InMemoryNodeService(final RicartAgrawalaService ricartService) {
        this.ricartService = Objects.requireNonNull(ricartService, "ricartService must not be null");
    }

    /**
     * Receives a REQUEST from a remote node and applies the Ricart-Agrawala
     * decision rules on the local node.
     *
     * @param fromNodeId identifier of the requesting node
     * @param timestamp  Lamport timestamp of the request
     */
    public void receiveRequest(final String fromNodeId, final long timestamp) {
        ricartService.handleIncomingRequest(fromNodeId, timestamp);
    }

    /**
     * Receives a REPLY from a remote node and completes the corresponding
     * pending future inside {@link RicartAgrawalaService}.
     *
     * @param fromNodeId identifier of the replying node
     * @param reply      reply payload
     */
    public void receiveReply(final String fromNodeId,
                             final edu.pswk.ricart.grpc.ReplyMessage reply) {
        ricartService.receiveReply(fromNodeId, reply);
    }
}

