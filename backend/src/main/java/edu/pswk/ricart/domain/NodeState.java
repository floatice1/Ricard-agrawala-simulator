package edu.pswk.ricart.domain;

/**
 * Sealed interface representing the state of a node in the Ricart-Agrawala
 * mutual exclusion algorithm.
 * <p>
 * The state captures whether a node is currently not interested in the
 * critical section ({@link Released}), is requesting access
 * ({@link Wanted}), already holds the critical section
 * ({@link Held}) or is considered failed ({@link Crashed}).
 * </p>
 */
public sealed interface NodeState
        permits NodeState.Released, NodeState.Wanted, NodeState.Held, NodeState.Crashed {

    /**
     * Node is not interested in entering the critical section.
     *
     * @param description human readable description of the state
     */
    record Released(String description) implements NodeState {
        /**
         * Creates a new released state with the given description.
         *
         * @param description human readable description of the state
         */
        public Released {
            if (description == null || description.isBlank()) {
                throw new IllegalArgumentException("description must not be null or blank");
            }
        }
    }

    /**
     * Node wants to enter the critical section and has broadcasted a request.
     *
     * @param timestamp   Lamport timestamp at which the request was sent
     * @param description human readable description of the state
     */
    record Wanted(long timestamp, String description) implements NodeState {

        private static final long MIN_TIMESTAMP = 0L;

        /**
         * Creates a new wanted state with the given timestamp and description.
         *
         * @param timestamp   Lamport timestamp of the request, must be non-negative
         * @param description human readable description of the state
         */
        public Wanted {
            if (timestamp < MIN_TIMESTAMP) {
                throw new IllegalArgumentException("timestamp must be non-negative");
            }
            if (description == null || description.isBlank()) {
                throw new IllegalArgumentException("description must not be null or blank");
            }
        }
    }

    /**
     * Node currently holds the critical section.
     *
     * @param entryTimestamp Lamport timestamp when the critical section was entered
     * @param description    human readable description of the state
     */
    record Held(long entryTimestamp, String description) implements NodeState {

        private static final long MIN_ENTRY_TIMESTAMP = 0L;

        /**
         * Creates a new held state with the given entry timestamp and description.
         *
         * @param entryTimestamp Lamport timestamp of entry, must be non-negative
         * @param description    human readable description of the state
         */
        public Held {
            if (entryTimestamp < MIN_ENTRY_TIMESTAMP) {
                throw new IllegalArgumentException("entryTimestamp must be non-negative");
            }
            if (description == null || description.isBlank()) {
                throw new IllegalArgumentException("description must not be null or blank");
            }
        }
    }

    /**
     * Node is considered crashed and should no longer participate in the
     * protocol until recovered.
     *
     * @param reason      textual explanation of the crash
     * @param description human readable description of the state
     */
    record Crashed(String reason, String description) implements NodeState {
        /**
         * Creates a new crashed state with the given reason and description.
         *
         * @param reason      textual explanation of the crash
         * @param description human readable description of the state
         */
        public Crashed {
            if (reason == null || reason.isBlank()) {
                throw new IllegalArgumentException("reason must not be null or blank");
            }
            if (description == null || description.isBlank()) {
                throw new IllegalArgumentException("description must not be null or blank");
            }
        }
    }
}

