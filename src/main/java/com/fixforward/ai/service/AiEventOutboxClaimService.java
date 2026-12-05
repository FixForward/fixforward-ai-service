package com.fixforward.ai.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.ai.domain.entity.AiEventOutbox;
import com.fixforward.ai.repository.AiEventOutboxRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Claims due outbox records and commits their publication leases.
 *
 * RabbitMQ calls must happen after this service returns so network I/O
 * never holds database row locks or an open database transaction.
 */
@Service
public class AiEventOutboxClaimService {

    private final AiEventOutboxRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final int batchSize;
    private final Duration leaseDuration;

    public AiEventOutboxClaimService(
            AiEventOutboxRepository repository,
            ObjectMapper objectMapper,
            Clock clock,
            @Value("${fixforward.ai.outbox.publisher.batch-size:10}")
            int batchSize,
            @Value("${fixforward.ai.outbox.publisher.lease-duration:2m}")
            Duration leaseDuration) {

        if (batchSize < 1) {
            throw new IllegalArgumentException(
                    "Outbox publisher batch size must be positive.");
        }

        if (leaseDuration == null
                || leaseDuration.isZero()
                || leaseDuration.isNegative()) {
            throw new IllegalArgumentException(
                    "Outbox publication lease duration must be positive.");
        }

        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.batchSize = batchSize;
        this.leaseDuration = leaseDuration;
    }

    /**
     * Claims a bounded batch of due events.
     *
     * The transaction locks candidate rows with SKIP LOCKED, assigns
     * publication leases, flushes the changes and commits before returning.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<ClaimedOutboxEvent> claimDueEvents() {
        Instant now = clock.instant();
        Instant leaseUntil = now.plus(leaseDuration);

        List<AiEventOutbox> candidates =
                repository.findDueForUpdateSkipLocked(now, batchSize);

        if (candidates.isEmpty()) {
            return List.of();
        }

        List<ClaimedOutboxEvent> claimed =
                new ArrayList<>(candidates.size());

        for (AiEventOutbox event : candidates) {
            event.markPublishing(now, leaseUntil);

            final String payloadJson;
            try {
                payloadJson = objectMapper.writeValueAsString(
                        event.getEventPayload());
            } catch (JsonProcessingException exception) {
                throw new IllegalStateException(
                        "Persisted outbox event could not be serialised.",
                        exception);
            }

            claimed.add(new ClaimedOutboxEvent(
                    event.getId(),
                    event.getEventId(),
                    event.getLeaseToken(),
                    event.getRoutingKey(),
                    payloadJson,
                    event.getPublishAttempts()));
        }

        repository.saveAllAndFlush(candidates);

        return List.copyOf(claimed);
    }

    /**
     * Immutable dispatcher input returned after the claim transaction commits.
     */
    public record ClaimedOutboxEvent(
            UUID outboxId,
            UUID eventId,
            UUID leaseToken,
            String routingKey,
            String payloadJson,
            int publishAttempt) {

        public ClaimedOutboxEvent {
            if (outboxId == null
                    || eventId == null
                    || leaseToken == null
                    || routingKey == null
                    || routingKey.isBlank()
                    || payloadJson == null
                    || publishAttempt < 1) {
                throw new IllegalArgumentException(
                        "Claimed outbox event is incomplete.");
            }
        }
    }
}