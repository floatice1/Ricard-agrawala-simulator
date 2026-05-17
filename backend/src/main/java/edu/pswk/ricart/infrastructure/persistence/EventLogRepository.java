package edu.pswk.ricart.infrastructure.persistence;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.UUID;

/**
 * Spring Data repository for accessing {@link EventLog} entries stored in
 * the H2 database.
 */
public interface EventLogRepository extends JpaRepository<EventLog, UUID> {

    /**
     * Finds events for a given node within a specific time range.
     *
     * @param nodeId     node identifier
     * @param from       start of the time range (inclusive)
     * @param to         end of the time range (exclusive)
     * @param pageable   paging information
     * @return a page of matching events
     */
    Page<EventLog> findByNodeIdAndOccurredAtBetween(String nodeId, Instant from, Instant to, Pageable pageable);
}

