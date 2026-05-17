package edu.pswk.ricart.domain.port;

import edu.pswk.ricart.grpc.ReplyMessage;
import edu.pswk.ricart.grpc.RequestMessage;

/**
 * Port through which the Ricart-Agrawala algorithm sends REQUEST and REPLY
 * messages to peer nodes. Infrastructure provides the implementation
 * (in-memory, gRPC, etc.); the domain only depends on this interface.
 */
public interface NodeTransport {

    /**
     * Sends a REQUEST to the target node without blocking for a reply.
     *
     * @param targetNodeId identifier of the destination node
     * @param request      request payload
     */
    void sendRequestAsync(String targetNodeId, RequestMessage request);

    /**
     * Sends a REPLY to the target node.
     *
     * @param targetNodeId identifier of the destination node
     * @param reply        reply payload
     */
    void sendReply(String targetNodeId, ReplyMessage reply);
}
