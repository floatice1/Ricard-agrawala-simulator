package edu.pswk.ricart.domain;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe implementation of a Lamport logical clock.
 * <p>
 * Lamport clocks provide a way to order events in a distributed system
 * without relying on physical time. Each node maintains a monotonically
 * increasing counter. The core rules are:
 * </p>
 * <ul>
 *     <li>Before each local event, a node increments its counter
 *     via {@link #tick()}.</li>
 *     <li>When sending a message, the current counter value is included.</li>
 *     <li>When receiving a message that carries a timestamp {@code T},
 *     the receiver applies {@link #update(long)} which sets its clock to
 *     {@code max(local, T) + 1}.</li>
 * </ul>
 * <p>
 * This implementation uses {@link AtomicLong} to guarantee thread safety
 * when accessed concurrently from multiple threads on the same node.
 * </p>
 */
public final class LamportClock {

    private static final long INITIAL_TIME = 0L;
    private static final long CLOCK_STEP = 1L;

    private final AtomicLong time;

    /**
     * Creates a new Lamport clock initialised to zero.
     */
    public LamportClock() {
        this.time = new AtomicLong(INITIAL_TIME);
    }

    /**
     * Advances the local clock for a local event and returns the new value.
     *
     * @return the incremented logical timestamp
     */
    public long tick() {
        return time.addAndGet(CLOCK_STEP);
    }

    /**
     * Updates the local clock based on a timestamp received from another node.
     * <p>
     * The new value is computed as:
     * {@code max(local, received) + 1}. This ensures that the local clock
     * always moves forward and that causally later events have greater
     * timestamps than causally earlier ones.
     * </p>
     *
     * @param received the timestamp received from a remote node
     * @return the updated logical timestamp
     */
    public long update(final long received) {
        return time.updateAndGet(current -> {
            final long candidate = Math.max(current, received);
            return candidate + CLOCK_STEP;
        });
    }

    /**
     * Returns the current logical time without modifying it.
     *
     * @return current logical timestamp
     */
    public long get() {
        return time.get();
    }
}

