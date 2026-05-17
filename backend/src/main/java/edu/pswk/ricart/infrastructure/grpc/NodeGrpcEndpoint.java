package edu.pswk.ricart.infrastructure.grpc;

import edu.pswk.ricart.algorithm.RicartAgrawalaService;
import edu.pswk.ricart.grpc.ReplyMessage;

import java.util.Objects;

/**
 * In-memory endpoint that receives incoming gRPC messages and delegates
 * them to the local {@link RicartAgrawalaService} instance.
 * One instance is created per logical node.
 */
public final class NodeGrpcEndpoint {

    private final RicartAgrawalaService ricartService;

    /**
     * Creates an endpoint bound to the given algorithm instance.
     *
     * @param ricartService local Ricart-Agrawala service
     */
    public NodeGrpcEndpoint(final RicartAgrawalaService ricartService) {
        this.ricartService = Objects.requireNonNull(ricartService, "ricartService must not be null");
    }

    /**
     * Routes an incoming REQUEST to the local algorithm for processing.
     *
     * @param fromNodeId identifier of the requesting node
     * @param timestamp  Lamport timestamp of the request
     */
    public void receiveRequest(final String fromNodeId, final long timestamp) {
        ricartService.handleIncomingRequest(fromNodeId, timestamp);
    }

    /**
     * Routes an incoming REPLY to the local algorithm, completing the
     * pending {@code CompletableFuture} for that peer.
     *
     * @param fromNodeId identifier of the replying node
     * @param reply      reply payload
     */
    public void receiveReply(final String fromNodeId, final ReplyMessage reply) {
        ricartService.receiveReply(fromNodeId, reply);
    }
}
