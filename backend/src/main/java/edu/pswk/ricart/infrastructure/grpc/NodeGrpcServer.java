package edu.pswk.ricart.infrastructure.grpc;

import com.google.protobuf.Empty;
import edu.pswk.ricart.grpc.HeartbeatMessage;
import edu.pswk.ricart.grpc.NodeServiceGrpc;
import edu.pswk.ricart.grpc.ReplyMessage;
import edu.pswk.ricart.grpc.RequestMessage;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * Per-node gRPC server that binds a TCP port and routes incoming
 * Ricart-Agrawala protocol messages to the local {@link NodeGrpcEndpoint}.
 * One instance is created per logical node when the simulation starts.
 */
public final class NodeGrpcServer extends NodeServiceGrpc.NodeServiceImplBase {

    private static final Logger LOGGER = LoggerFactory.getLogger(NodeGrpcServer.class);
    private static final long TERMINATION_TIMEOUT_SECONDS = 5L;

    private final NodeGrpcEndpoint endpoint;
    private final int port;
    private Server server;

    /**
     * Creates a gRPC server for a single logical node.
     *
     * @param endpoint the local endpoint that handles incoming messages
     * @param port     TCP port on which the server will listen
     */
    public NodeGrpcServer(final NodeGrpcEndpoint endpoint, final int port) {
        this.endpoint = Objects.requireNonNull(endpoint, "endpoint must not be null");
        this.port = port;
    }

    /**
     * Binds the TCP port and starts accepting connections.
     *
     * @throws IOException if the port is already in use or cannot be bound
     */
    public void start() throws IOException {
        server = ServerBuilder.forPort(port)
                .addService(this)
                .build()
                .start();
        LOGGER.info("gRPC server started on port {}", port);
    }

    /**
     * Initiates a graceful shutdown, waiting up to 5 seconds before forcing.
     */
    public void shutdown() {
        if (server == null) {
            return;
        }
        server.shutdown();
        try {
            if (!server.awaitTermination(TERMINATION_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                server.shutdownNow();
            }
        } catch (InterruptedException ex) {
            server.shutdownNow();
            Thread.currentThread().interrupt();
            LOGGER.warn("Interrupted while awaiting gRPC server shutdown on port {}", port, ex);
        }
        LOGGER.info("gRPC server stopped on port {}", port);
    }

    @Override
    public void sendRequest(final RequestMessage req,
                            final StreamObserver<Empty> responseObserver) {
        endpoint.receiveRequest(req.getNodeId(), req.getTimestamp());
        responseObserver.onNext(Empty.getDefaultInstance());
        responseObserver.onCompleted();
    }

    @Override
    public void sendReply(final ReplyMessage req,
                          final StreamObserver<Empty> responseObserver) {
        endpoint.receiveReply(req.getFromNodeId(), req);
        responseObserver.onNext(Empty.getDefaultInstance());
        responseObserver.onCompleted();
    }

    @Override
    public void sendHeartbeat(final HeartbeatMessage req,
                              final StreamObserver<HeartbeatMessage> responseObserver) {
        responseObserver.onNext(req);
        responseObserver.onCompleted();
    }
}
