package edu.pswk.ricart.algorithm;

import com.google.protobuf.Empty;
import edu.pswk.ricart.algorithm.RicartAgrawalaService.FaultInjectionService;
import edu.pswk.ricart.algorithm.RicartAgrawalaService.NodeClient;
import edu.pswk.ricart.domain.Node;
import edu.pswk.ricart.grpc.NodeServiceGrpc;
import edu.pswk.ricart.grpc.ReplyMessage;
import edu.pswk.ricart.grpc.RequestMessage;
import io.grpc.Context;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * gRPC-based implementation of {@link NodeClient} that sends Ricart-Agrawala
 * REQUEST and REPLY messages over real TCP connections using the gRPC protocol.
 * <p>
 * One instance is created per logical node. Each peer gets its own
 * {@link ManagedChannel} connecting to the peer's host and port. Channels
 * connect lazily on the first RPC call, so all {@link NodeGrpcServer} instances
 * should be started before any algorithm messages are exchanged.
 * </p>
 * <p>
 * Both {@link #sendRequestAsync} and {@link #sendReply} use the async
 * (non-blocking) gRPC stub to avoid holding Netty worker threads. Errors
 * are logged but never propagated — the algorithm's existing timeout mechanism
 * handles unresponsive peers.
 * </p>
 */
public final class GrpcNodeClient implements NodeClient {

    private static final Logger LOGGER = LoggerFactory.getLogger(GrpcNodeClient.class);
    private static final long CHANNEL_SHUTDOWN_TIMEOUT_SECONDS = 5L;

    private final String selfNodeId;
    private final FaultInjectionService faultService;
    private final ScheduledExecutorService scheduler;
    private final Map<String, ManagedChannel> channels;
    private final Map<String, NodeServiceGrpc.NodeServiceStub> stubs;

    /**
     * Creates a client with one gRPC channel per peer.
     *
     * @param self        the local node descriptor (used for self-partition/latency checks)
     * @param peers       list of peer nodes (host + port used to open channels)
     * @param faultService fault injection service used to check partition and latency state
     */
    public GrpcNodeClient(final Node self, final List<Node> peers,
                          final FaultInjectionService faultService) {
        Objects.requireNonNull(self, "self must not be null");
        Objects.requireNonNull(peers, "peers must not be null");
        Objects.requireNonNull(faultService, "faultService must not be null");
        this.selfNodeId   = self.nodeId();
        this.faultService = faultService;
        this.scheduler    = Executors.newScheduledThreadPool(1);
        this.channels = new HashMap<>();
        this.stubs = new HashMap<>();
        for (final Node peer : peers) {
            final ManagedChannel channel = ManagedChannelBuilder
                    .forAddress(peer.host(), peer.port())
                    .usePlaintext()
                    .build();
            channels.put(peer.nodeId(), channel);
            stubs.put(peer.nodeId(), NodeServiceGrpc.newStub(channel));
        }
    }

    /**
     * Sends a REQUEST message asynchronously to the target node over gRPC.
     * The call returns immediately; the server-side ack is ignored.
     * <p>
     * The message is silently dropped when either the sender or the target is
     * network-partitioned. If the sender has an artificial latency configured,
     * the gRPC call is scheduled after that delay.
     * </p>
     *
     * @param targetNodeId identifier of the target node
     * @param msg          request payload
     */
    @Override
    public void sendRequestAsync(final String targetNodeId, final RequestMessage msg) {
        final NodeServiceGrpc.NodeServiceStub stub = stubs.get(targetNodeId);
        if (stub == null) {
            LOGGER.warn("No gRPC channel for target '{}', dropping REQUEST", targetNodeId);
            return;
        }
        if (faultService.isPartitioned(selfNodeId) || faultService.isPartitioned(targetNodeId)) {
            LOGGER.debug("REQUEST dropped — partition active: self={} target={}", selfNodeId, targetNodeId);
            return;
        }
        final long delayMs = faultService.getLatencyMs(selfNodeId);
        if (delayMs > 0) {
            final Context fork = Context.ROOT.fork();
            scheduler.schedule(
                    () -> fork.run(() -> stub.sendRequest(msg, noopObserver("sendRequest", targetNodeId))),
                    delayMs, TimeUnit.MILLISECONDS);
            return;
        }
        final Context previous = Context.ROOT.attach();
        try {
            stub.sendRequest(msg, noopObserver("sendRequest", targetNodeId));
        } finally {
            Context.ROOT.detach(previous);
        }
    }

    /**
     * Sends a REPLY message asynchronously to the target node over gRPC.
     * The call returns immediately; the server-side ack is ignored.
     * <p>
     * The message is silently dropped when either the sender or the target is
     * network-partitioned. If the sender has an artificial latency configured,
     * the gRPC call is scheduled after that delay.
     * </p>
     *
     * @param targetNodeId identifier of the target node
     * @param msg          reply payload
     */
    @Override
    public void sendReply(final String targetNodeId, final ReplyMessage msg) {
        final NodeServiceGrpc.NodeServiceStub stub = stubs.get(targetNodeId);
        if (stub == null) {
            LOGGER.warn("No gRPC channel for target '{}', dropping REPLY", targetNodeId);
            return;
        }
        if (faultService.isPartitioned(selfNodeId) || faultService.isPartitioned(targetNodeId)) {
            LOGGER.debug("REPLY dropped — partition active: self={} target={}", selfNodeId, targetNodeId);
            return;
        }
        final long delayMs = faultService.getLatencyMs(selfNodeId);
        if (delayMs > 0) {
            final Context fork = Context.ROOT.fork();
            scheduler.schedule(
                    () -> fork.run(() -> stub.sendReply(msg, noopObserver("sendReply", targetNodeId))),
                    delayMs, TimeUnit.MILLISECONDS);
            return;
        }
        final Context previous = Context.ROOT.attach();
        try {
            stub.sendReply(msg, noopObserver("sendReply", targetNodeId));
        } finally {
            Context.ROOT.detach(previous);
        }
    }

    /**
     * Gracefully shuts down the latency scheduler and all open gRPC channels,
     * waiting up to 5 seconds each for in-flight calls to complete.
     */
    public void shutdown() {
        scheduler.shutdownNow();
        channels.values().forEach(ch -> {
            ch.shutdown();
            try {
                if (!ch.awaitTermination(CHANNEL_SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    ch.shutdownNow();
                }
            } catch (InterruptedException ex) {
                ch.shutdownNow();
                Thread.currentThread().interrupt();
                LOGGER.warn("Interrupted while shutting down gRPC channel", ex);
            }
        });
        channels.clear();
        stubs.clear();
    }

    private StreamObserver<Empty> noopObserver(final String method, final String targetId) {
        return new StreamObserver<>() {
            @Override
            public void onNext(final Empty value) { /* fire-and-forget — ack ignored */ }

            @Override
            public void onCompleted() { /* nothing to do */ }

            @Override
            public void onError(final Throwable t) {
                LOGGER.error("gRPC {} to '{}' failed: {}", method, targetId, t.getMessage(), t);
            }
        };
    }
}
