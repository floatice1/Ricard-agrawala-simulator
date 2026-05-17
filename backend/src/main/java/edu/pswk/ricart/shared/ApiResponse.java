package edu.pswk.ricart.shared;

import java.time.Instant;
import java.util.Objects;

/**
 * Generic wrapper for REST responses exposing consistent metadata such as
 * the timestamp and request identifier in addition to the actual payload.
 *
 * @param <T> type of the wrapped payload
 */
public final class ApiResponse<T> {

    private final T data;
    private final Instant timestamp;
    private final String requestId;

    /**
     * Creates a new response instance.
     *
     * @param data      response payload
     * @param timestamp time when the response was created
     * @param requestId identifier of the originating request
     */
    public ApiResponse(final T data, final Instant timestamp, final String requestId) {
        this.data = data;
        this.timestamp = Objects.requireNonNull(timestamp, "timestamp must not be null");
        this.requestId = Objects.requireNonNull(requestId, "requestId must not be null");
    }

    /**
     * Factory method that populates the timestamp with {@link Instant#now()}.
     *
     * @param data      response payload
     * @param requestId identifier of the originating request
     * @param <T>       payload type
     * @return response instance
     */
    public static <T> ApiResponse<T> of(final T data, final String requestId) {
        return new ApiResponse<>(data, Instant.now(), requestId);
    }

    /**
     * Returns the wrapped payload.
     *
     * @return response payload
     */
    public T getData() {
        return data;
    }

    /**
     * Returns the response creation timestamp.
     *
     * @return timestamp
     */
    public Instant getTimestamp() {
        return timestamp;
    }

    /**
     * Returns the request identifier associated with this response.
     *
     * @return request identifier
     */
    public String getRequestId() {
        return requestId;
    }
}

