package edu.pswk.ricart.infrastructure.grpc;

import edu.pswk.ricart.domain.Node;
import edu.pswk.ricart.domain.port.NodeFaultState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages the lifecycle of per-node gRPC servers and transport clients.
 * Extracted from the simulation orchestrator so that the orchestrator can
 * focus on the algorithm while this class owns all gRPC infrastructure concerns.
 */
@Component
public class GrpcInfrastructureManager {

    private static final Logger LOGGER = LoggerFactory.getLogger(GrpcInfrastructureManager.class);

    private final Map<String, NodeGrpcServer>    grpcServers    = new ConcurrentHashMap<>();
    private final Map<String, GrpcNodeTransport> grpcTransports = new ConcurrentHashMap<>();

    /**
     * Creates and registers a {@link GrpcNodeTransport} for the given node.
     *
     * @param self       the local node descriptor
     * @param peers      peer descriptors whose host+port open gRPC channels
     * @param faultState fault state port used for partition/latency checks
     * @return the newly created transport
     */
    public GrpcNodeTransport createTransport(
            final Node self,
            final List<Node> peers,
            final NodeFaultState faultState
    ) {
        final GrpcNodeTransport transport = new GrpcNodeTransport(self, peers, faultState);
        grpcTransports.put(self.nodeId(), transport);
        return transport;
    }

    /**
     * Starts a gRPC server for the given node on its configured port.
     *
     * @param node     node descriptor providing the port number
     * @param endpoint the endpoint that will handle incoming messages
     * @throws IOException if the port cannot be bound
     */
    public void startServer(final Node node, final NodeGrpcEndpoint endpoint) throws IOException {
        final NodeGrpcServer server = new NodeGrpcServer(endpoint, node.port());
        server.start();
        grpcServers.put(node.nodeId(), server);
    }

    /**
     * Gracefully shuts down all registered gRPC servers and transport clients.
     * Safe to call multiple times.
     */
    public void shutdownAll() {
        LOGGER.info("Shutting down {} gRPC server(s) and {} transport(s)",
                grpcServers.size(), grpcTransports.size());
        grpcServers.values().forEach(NodeGrpcServer::shutdown);
        grpcServers.clear();
        grpcTransports.values().forEach(GrpcNodeTransport::shutdown);
        grpcTransports.clear();
    }
}
