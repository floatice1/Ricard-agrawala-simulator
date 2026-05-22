package edu.pswk.ricart.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class LamportClockTest {

    @Test
    @DisplayName("Initial value is zero")
    public void initialValueIsZero() {
        assertEquals(0L, new LamportClock().get());
    }

    @Test
    @DisplayName("tick increments by one each call")
    public void tickIncrementsMonotonically() {
        final LamportClock clock = new LamportClock();
        assertEquals(1L, clock.tick());
        assertEquals(2L, clock.tick());
        assertEquals(3L, clock.tick());
    }

    @Test
    @DisplayName("update takes max(local, received) + 1 when received is larger")
    public void updateTakesReceivedPlusOneWhenLarger() {
        final LamportClock clock = new LamportClock();
        clock.tick(); // local = 1
        final long result = clock.update(10L);
        assertEquals(11L, result);
        assertEquals(11L, clock.get());
    }

    @Test
    @DisplayName("update takes local + 1 when local is larger")
    public void updateTakesLocalPlusOneWhenLocalIsLarger() {
        final LamportClock clock = new LamportClock();
        clock.tick(); // 1
        clock.tick(); // 2
        clock.tick(); // 3 — local=3, received=1
        final long result = clock.update(1L);
        assertEquals(4L, result);
    }

    @Test
    @DisplayName("update takes received + 1 when equal to local")
    public void updateTakesReceivedPlusOneWhenEqual() {
        final LamportClock clock = new LamportClock();
        clock.tick(); // local = 1
        final long result = clock.update(1L);
        assertEquals(2L, result);
    }

    @Test
    @DisplayName("get returns current value without advancing the clock")
    public void getDoesNotAdvanceClock() {
        final LamportClock clock = new LamportClock();
        clock.tick();
        final long before = clock.get();
        final long after  = clock.get();
        assertEquals(before, after);
        assertTrue(before > 0);
    }
}
