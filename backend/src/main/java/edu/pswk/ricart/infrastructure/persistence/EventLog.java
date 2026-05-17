package edu.pswk.ricart.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.GenericGenerator;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * JPA entity representing a single simulation event that can be displayed
 * in the administrative log view.
 */
@Entity
@Table(name = "event_log")
public class EventLog {

    @Id
    @GeneratedValue(generator = "uuid2")
    @GenericGenerator(name = "uuid2", strategy = "org.hibernate.id.UUIDGenerator")
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "node_id", nullable = false)
    private String nodeId;

    @Column(name = "event_type", nullable = false)
    private String eventType;

    @Column(name = "payload", nullable = false, length = 4096)
    private String payload;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    /**
     * JPA no-args constructor.
     */
    protected EventLog() {
        // for JPA
    }

    /**
     * Creates a new event log entry.
     *
     * @param nodeId     node identifier associated with the event
     * @param eventType  event type identifier
     * @param payload    JSON payload
     * @param occurredAt time when the event occurred
     */
    public EventLog(
            final String nodeId,
            final String eventType,
            final String payload,
            final Instant occurredAt
    ) {
        this.nodeId = Objects.requireNonNull(nodeId, "nodeId must not be null");
        this.eventType = Objects.requireNonNull(eventType, "eventType must not be null");
        this.payload = Objects.requireNonNull(payload, "payload must not be null");
        this.occurredAt = Objects.requireNonNull(occurredAt, "occurredAt must not be null");
    }

    /**
     * Returns the identifier of this log entry.
     *
     * @return entry identifier
     */
    public UUID getId() {
        return id;
    }

    /**
     * Returns the associated node identifier.
     *
     * @return node identifier
     */
    public String getNodeId() {
        return nodeId;
    }

    /**
     * Returns the type of the logged event.
     *
     * @return event type
     */
    public String getEventType() {
        return eventType;
    }

    /**
     * Returns the JSON payload of the event.
     *
     * @return JSON payload
     */
    public String getPayload() {
        return payload;
    }

    /**
     * Returns the timestamp when the event occurred.
     *
     * @return occurrence time
     */
    public Instant getOccurredAt() {
        return occurredAt;
    }
}

