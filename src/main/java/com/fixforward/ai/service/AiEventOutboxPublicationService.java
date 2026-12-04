package com.fixforward.ai.service;

import com.fixforward.ai.domain.entity.AiEventOutbox;
import com.fixforward.ai.repository.AiEventOutboxRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * Persists publication outcomes after RabbitMQ interaction.
 *
 * Each operation locks the outbox row and verifies the claim-specific
 * lease token before changing publication state. A stale publisher
 * therefore cannot overwrite a newer dispatcher claim.
 */
@Service
public class AiEventOutboxPublicationService {

    private final AiEventOutboxRepository repository;
    private final Clock clock;
    private final AiEventOutboxPublicationRetryPolicy retryPolicy;

    public AiEventOutboxPublicationService(
            AiEventOutboxRepository repository,
            Clock clock,
            AiEventOutboxPublicationRetryPolicy retryPolicy) {

        this.repository = repository;
        this.clock = clock;
        this.retryPolicy = retryPolicy;
    }

    /**
     * Records a successful broker confirmation.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markPublished(UUID outboxId, UUID expectedLeaseToken) {
        if (expectedLeaseToken == null) {
            throw new IllegalArgumentException(
                    "Expected publication lease token must not be null.");
        }

        AiEventOutbox event = lockEvent(outboxId);

        event.markPublished(expectedLeaseToken, clock.instant());

        repository.saveAndFlush(event);
    }

    /**
     * Returns a failed publication to PENDING using capped exponential backoff.
     *
     * The row is retained regardless of the number of publication attempts.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void scheduleRetry(
            UUID outboxId,
            UUID expectedLeaseToken,
            String errorCode) {

        if (expectedLeaseToken == null) {
            throw new IllegalArgumentException(
                    "Expected publication lease token must not be null.");
        }

        AiEventOutbox event = lockEvent(outboxId);

        Instant now = clock.instant();

        Instant nextAttemptAt = retryPolicy.nextAttemptAt(
                now,
                event.getPublishAttempts());

        event.schedulePublicationRetry(
                expectedLeaseToken,
                nextAttemptAt,
                errorCode);

        repository.saveAndFlush(event);
    }

    private AiEventOutbox lockEvent(UUID outboxId) {
        if (outboxId == null) {
            throw new IllegalArgumentException(
                    "Outbox record ID must not be null.");
        }

        return repository.findByIdForUpdate(outboxId)
                .orElseThrow(() -> new IllegalStateException(
                        "Outbox record does not exist."));
    }
}