package edu.pswk.ricart.algorithm;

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
 * Per-node gRPC server that binds a TCP port and delegates incoming
 * Ricart-Agrawala protocol messages to the local {@link InMemoryNodeService}.
 * <p>
 * One instance is created per logical node when the simulation starts.
 * Call {@link #start()} to bind the port and {@link #shutdown()} to release
 * it when the simulation is reset or stopped.
 * </p>
 */
public final class NodeGrpcServer extends NodeServiceGrpc.NodeServiceImplBase {

    private static final Logger LOGGER = LoggerFactory.getLogger(NodeGrpcServer.class);
    private static final long TERMINATION_TIMEOUT_SECONDS = 5L;

    private final InMemoryNodeService endpoint;
    private final int port;
    private Server server;

    /**
     * Creates a gRPC server for a single logical node.
     *
     * @param endpoint the local node service that handles incoming messages
     * @param port     TCP port on which the server will listen
     */
    public NodeGrpcServer(final InMemoryNodeService endpoint, final int port) {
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
     * Initiates a graceful shutdown and waits up to 5 seconds for in-flight
     * RPCs to complete before forcing termination.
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

    /**
     * Receives a REQUEST from a remote node and delegates it to the local
     * Ricart-Agrawala service for processing.
     */
    @Override
    public void sendRequest(final RequestMessage req,
                            final StreamObserver<Empty> responseObserver) {
        endpoint.receiveRequest(req.getNodeId(), req.getTimestamp());
        responseObserver.onNext(Empty.getDefaultInstance());
        responseObserver.onCompleted();
    }

    /**
     * Receives a REPLY from a remote node and completes the corresponding
     * pending future inside the local Ricart-Agrawala service.
     */
    @Override
    public void sendReply(final ReplyMessage req,
                          final StreamObserver<Empty> responseObserver) {
        endpoint.receiveReply(req.getFromNodeId(), req);
        responseObserver.onNext(Empty.getDefaultInstance());
        responseObserver.onCompleted();
    }

    /**
     * Echoes the heartbeat back to the caller for liveness probing.
     */
    @Override
    public void sendHeartbeat(final HeartbeatMessage req,
                              final StreamObserver<HeartbeatMessage> responseObserver) {
        responseObserver.onNext(req);
        responseObserver.onCompleted();
    }
}
