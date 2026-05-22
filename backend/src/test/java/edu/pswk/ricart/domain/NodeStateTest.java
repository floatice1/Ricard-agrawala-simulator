package edu.pswk.ricart.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class NodeStateTest {

    @Test
    @DisplayName("Released stores description")
    public void released_storesDescription() {
        final NodeState.Released state = new NodeState.Released("idle");
        assertEquals("idle", state.description());
        assertInstanceOf(NodeState.class, state);
    }

    @Test
    @DisplayName("Released throws when description is blank")
    public void released_throwsOnBlankDescription() {
        assertThrows(IllegalArgumentException.class, () -> new NodeState.Released(""));
    }

    @Test
    @DisplayName("Released throws when description is null")
    public void released_throwsOnNullDescription() {
        assertThrows(IllegalArgumentException.class, () -> new NodeState.Released(null));
    }

    @Test
    @DisplayName("Wanted stores timestamp and description")
    public void wanted_storesFields() {
        final NodeState.Wanted state = new NodeState.Wanted(42L, "requesting");
        assertEquals(42L, state.timestamp());
        assertEquals("requesting", state.description());
    }

    @Test
    @DisplayName("Wanted throws when timestamp is negative")
    public void wanted_throwsOnNegativeTimestamp() {
        assertThrows(IllegalArgumentException.class, () -> new NodeState.Wanted(-1L, "requesting"));
    }

    @Test
    @DisplayName("Wanted throws when description is blank")
    public void wanted_throwsOnBlankDescription() {
        assertThrows(IllegalArgumentException.class, () -> new NodeState.Wanted(0L, ""));
    }

    @Test
    @DisplayName("Held stores entryTimestamp and description")
    public void held_storesFields() {
        final NodeState.Held state = new NodeState.Held(10L, "in CS");
        assertEquals(10L, state.entryTimestamp());
        assertEquals("in CS", state.description());
    }

    @Test
    @DisplayName("Held throws when entryTimestamp is negative")
    public void held_throwsOnNegativeTimestamp() {
        assertThrows(IllegalArgumentException.class, () -> new NodeState.Held(-5L, "in CS"));
    }

    @Test
    @DisplayName("Crashed stores reason and description")
    public void crashed_storesFields() {
        final NodeState.Crashed state = new NodeState.Crashed("timeout", "node failed");
        assertEquals("timeout", state.reason());
        assertEquals("node failed", state.description());
    }

    @Test
    @DisplayName("Crashed throws when reason is blank")
    public void crashed_throwsOnBlankReason() {
        assertThrows(IllegalArgumentException.class, () -> new NodeState.Crashed("", "desc"));
    }

    @Test
    @DisplayName("Crashed throws when description is null")
    public void crashed_throwsOnNullDescription() {
        assertThrows(IllegalArgumentException.class, () -> new NodeState.Crashed("reason", null));
    }
}
