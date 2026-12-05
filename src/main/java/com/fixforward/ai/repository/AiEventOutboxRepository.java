package com.fixforward.ai.repository;

import com.fixforward.ai.domain.entity.AiEventOutbox;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.UUID;

/**
 * Persistence access for transactional AI event outbox records.
 */
public interface AiEventOutboxRepository
        extends JpaRepository<AiEventOutbox, UUID> {

    Optional<AiEventOutbox> findByEventId(UUID eventId);

    List<AiEventOutbox> findByCorrelationId(UUID correlationId);

    /**
     * Obtains a pessimistic write lock before acknowledging or rescheduling
     * a publication claim. The caller must execute inside a transaction.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT event FROM AiEventOutbox event WHERE event.id = :outboxId")
    Optional<AiEventOutbox> findByIdForUpdate(
            @Param("outboxId") UUID outboxId);
    /**
     * Locks due pending events and expired publication leases in creation order.
     *
     * SKIP LOCKED allows concurrent dispatchers to claim disjoint batches.
     * The caller must run this method within a transaction and persist the
     * updated lease state before the transaction completes.
     */
    @Query(value = """
            SELECT *
            FROM ai_event_outbox
            WHERE (
                (status = 'PENDING' AND next_attempt_at <= :now)
                OR
                (status = 'PUBLISHING' AND locked_until <= :now)
            )
            ORDER BY created_at ASC
            LIMIT :batchSize
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<AiEventOutbox> findDueForUpdateSkipLocked(
            @Param("now") Instant now,
            @Param("batchSize") int batchSize);
}