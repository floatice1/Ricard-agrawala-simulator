package edu.pswk.ricart.persistence;

import edu.pswk.ricart.infrastructure.persistence.EventLog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class EventLogTest {

    @Test
    @DisplayName("constructor stores fields and getters return them")
    public void constructor_storesAndReturnsFields() {
        final Instant now = Instant.now();
        final EventLog log = new EventLog("node-1", "STATE_CHANGE", "{\"state\":\"HELD\"}", now);

        assertEquals("node-1", log.getNodeId());
        assertEquals("STATE_CHANGE", log.getEventType());
        assertEquals("{\"state\":\"HELD\"}", log.getPayload());
        assertEquals(now, log.getOccurredAt());
    }

    @Test
    @DisplayName("constructor throws when nodeId is null")
    public void constructor_throwsOnNullNodeId() {
        assertThrows(NullPointerException.class, () ->
                new EventLog(null, "TYPE", "{}", Instant.now()));
    }

    @Test
    @DisplayName("constructor throws when eventType is null")
    public void constructor_throwsOnNullEventType() {
        assertThrows(NullPointerException.class, () ->
                new EventLog("node-1", null, "{}", Instant.now()));
    }

    @Test
    @DisplayName("constructor throws when payload is null")
    public void constructor_throwsOnNullPayload() {
        assertThrows(NullPointerException.class, () ->
                new EventLog("node-1", "TYPE", null, Instant.now()));
    }

    @Test
    @DisplayName("constructor throws when occurredAt is null")
    public void constructor_throwsOnNullOccurredAt() {
        assertThrows(NullPointerException.class, () ->
                new EventLog("node-1", "TYPE", "{}", null));
    }
}
