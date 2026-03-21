package edu.pswk.ricart.algorithm;

import edu.pswk.ricart.algorithm.RicartAgrawalaService.NodeClient;
import edu.pswk.ricart.grpc.ReplyMessage;
import edu.pswk.ricart.grpc.RequestMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
/**
 * In-memory implementation of {@link NodeClient} that routes REQUEST and
 * REPLY messages directly between {@link InMemoryNodeService} instances
 * using a shared {@link ExecutorService} instead of a real network.
 */
public final class DirectNodeClient implements NodeClient {

    private static final Logger LOGGER = LoggerFactory.getLogger(DirectNodeClient.class);

    private final String localNodeId;
    private final Map<String, InMemoryNodeService> allNodes;
    private final ExecutorService executor;
    private final ExecutorService replyExecutor;

    /**
     * Creates a new client instance for the given local node identifier.
     *
     * @param localNodeId identifier of the node that owns this client
     * @param allNodes    registry of all in-memory node services
     * @param executor    shared executor used to dispatch asynchronous calls
     */
    public DirectNodeClient(
            final String localNodeId,
            final Map<String, InMemoryNodeService> allNodes,
            final ExecutorService executor,
            final ExecutorService replyExecutor
    ) {
        this.localNodeId = Objects.requireNonNull(localNodeId, "localNodeId must not be null");
        this.allNodes = Objects.requireNonNull(allNodes, "allNodes must not be null");
        this.executor = Objects.requireNonNull(executor, "executor must not be null");
        this.replyExecutor = Objects.requireNonNull(replyExecutor, "replyExecutor must not be null");
    }

    @Override
    public void sendRequestAsync(final String targetNodeId, final RequestMessage requestMessage) {
        LOGGER.debug(
                "Node {} sending REQUEST to {} — known nodes: {}",
                localNodeId,
                targetNodeId,
                allNodes.keySet()
        );
        final InMemoryNodeService target = allNodes.get(targetNodeId);
        if (target == null) {
            return;
        }
        executor.submit(() ->
                target.receiveRequest(localNodeId, requestMessage.getTimestamp()));
    }

    @Override
    public void sendReply(final String targetNodeId, final ReplyMessage replyMessage) {
        final InMemoryNodeService target = allNodes.get(targetNodeId);
        if (target == null) {
            return;
        }
        LOGGER.info("=== sendReply submitting === from={} to={}", localNodeId, targetNodeId);
        replyExecutor.submit(() -> {
            LOGGER.info("=== sendReply executing === from={} to={}", localNodeId, targetNodeId);
            target.receiveReply(localNodeId, replyMessage);
        });
        LOGGER.info("=== sendReply submitted === from={} to={}", localNodeId, targetNodeId);
    }
}

