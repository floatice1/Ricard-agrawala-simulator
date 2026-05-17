package edu.pswk.ricart.infrastructure.grpc;

import com.google.protobuf.Empty;
import edu.pswk.ricart.domain.Node;
import edu.pswk.ricart.domain.port.NodeFaultState;
import edu.pswk.ricart.domain.port.NodeTransport;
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
 * gRPC-based implementation of {@link NodeTransport} that sends REQUEST and
 * REPLY messages over real TCP connections. One instance per logical node;
 * each peer gets its own {@link ManagedChannel} connecting to the peer's
 * host and port.
 * <p>
 * Messages are silently dropped when either endpoint is network-partitioned.
 * Latency faults are honoured by scheduling the gRPC call on a background
 * executor after the configured delay.
 * </p>
 */
public final class GrpcNodeTransport implements NodeTransport {

    private static final Logger LOGGER = LoggerFactory.getLogger(GrpcNodeTransport.class);
    private static final long CHANNEL_SHUTDOWN_TIMEOUT_SECONDS = 5L;

    private final String selfNodeId;
    private final NodeFaultState faultState;
    private final ScheduledExecutorService scheduler;
    private final Map<String, ManagedChannel> channels;
    private final Map<String, NodeServiceGrpc.NodeServiceStub> stubs;

    /**
     * Creates a transport with one gRPC channel per peer.
     *
     * @param self       local node descriptor
     * @param peers      list of peer nodes (host + port used to open channels)
     * @param faultState fault state port used to check partition and latency
     */
    public GrpcNodeTransport(final Node self, final List<Node> peers,
                              final NodeFaultState faultState) {
        Objects.requireNonNull(self, "self must not be null");
        Objects.requireNonNull(peers, "peers must not be null");
        Objects.requireNonNull(faultState, "faultState must not be null");
        this.selfNodeId = self.nodeId();
        this.faultState = faultState;
        this.scheduler  = Executors.newScheduledThreadPool(1);
        this.channels   = new HashMap<>();
        this.stubs      = new HashMap<>();
        for (final Node peer : peers) {
            final ManagedChannel channel = ManagedChannelBuilder
                    .forAddress(peer.host(), peer.port())
                    .usePlaintext()
                    .build();
            channels.put(peer.nodeId(), channel);
            stubs.put(peer.nodeId(), NodeServiceGrpc.newStub(channel));
        }
    }

    @Override
    public void sendRequestAsync(final String targetNodeId, final RequestMessage msg) {
        final NodeServiceGrpc.NodeServiceStub stub = stubs.get(targetNodeId);
        if (stub == null) {
            LOGGER.warn("No gRPC channel for '{}', dropping REQUEST", targetNodeId);
            return;
        }
        if (faultState.isPartitioned(selfNodeId) || faultState.isPartitioned(targetNodeId)) {
            LOGGER.debug("REQUEST dropped — partition: self={} target={}", selfNodeId, targetNodeId);
            return;
        }
        final long delayMs = faultState.getLatencyMs(selfNodeId);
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

    @Override
    public void sendReply(final String targetNodeId, final ReplyMessage msg) {
        final NodeServiceGrpc.NodeServiceStub stub = stubs.get(targetNodeId);
        if (stub == null) {
            LOGGER.warn("No gRPC channel for '{}', dropping REPLY", targetNodeId);
            return;
        }
        if (faultState.isPartitioned(selfNodeId) || faultState.isPartitioned(targetNodeId)) {
            LOGGER.debug("REPLY dropped — partition: self={} target={}", selfNodeId, targetNodeId);
            return;
        }
        final long delayMs = faultState.getLatencyMs(selfNodeId);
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
     * Gracefully shuts down the latency scheduler and all open gRPC channels.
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
            @Override public void onNext(final Empty value) { /* fire-and-forget */ }
            @Override public void onCompleted() { /* nothing to do */ }
            @Override public void onError(final Throwable t) {
                LOGGER.error("gRPC {} to '{}' failed: {}", method, targetId, t.getMessage(), t);
            }
        };
    }
}
