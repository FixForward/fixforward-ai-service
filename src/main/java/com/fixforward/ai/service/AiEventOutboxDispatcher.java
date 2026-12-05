package com.fixforward.ai.service;

import com.fixforward.ai.service.AiEventOutboxClaimService.ClaimedOutboxEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Dispatches claimed outbox events without holding database transactions
 * open during RabbitMQ network operations.
 *
 * Broker-confirmed events are marked published in a separate transaction.
 * Failed publications are returned to PENDING with controlled backoff.
 */
@Service
@ConditionalOnProperty(
        prefix = "fixforward.ai.outbox.publisher",
        name = "enabled",
        havingValue = "true")
public class AiEventOutboxDispatcher {

    private static final Logger log =
            LoggerFactory.getLogger(AiEventOutboxDispatcher.class);

    private final AiEventOutboxClaimService claimService;
    private final AiAssessmentEventPublisher eventPublisher;
    private final AiEventOutboxPublicationService publicationService;

    public AiEventOutboxDispatcher(
            AiEventOutboxClaimService claimService,
            AiAssessmentEventPublisher eventPublisher,
            AiEventOutboxPublicationService publicationService) {

        this.claimService = claimService;
        this.eventPublisher = eventPublisher;
        this.publicationService = publicationService;
    }

    @Scheduled(
            fixedDelayString =
                    "${fixforward.ai.outbox.publisher.poll-interval:1s}")
    public void dispatchDueEvents() {
        final List<ClaimedOutboxEvent> events;

        try {
            events = claimService.claimDueEvents();
        } catch (RuntimeException exception) {
            log.error(
                    "Unable to claim assessment outbox events. "
                            + "The next scheduled poll will retry.",
                    exception);
            return;
        }

        for (ClaimedOutboxEvent event : events) {
            publishOne(event);
        }
    }

    private void publishOne(ClaimedOutboxEvent event) {
        try {
            eventPublisher.publish(event);
        } catch (AiEventPublicationException exception) {
            scheduleRetry(event, exception.getErrorCode());
            return;
        } catch (RuntimeException exception) {
            scheduleRetry(event, "PUBLISH_FAILED");
            return;
        }

        try {
            publicationService.markPublished(
                    event.outboxId(),
                    event.leaseToken());

        } catch (RuntimeException exception) {
            // RabbitMQ may already have accepted the event. Do not schedule
            // a new retry using a potentially stale lease. The lease will
            // expire and the outbox may publish again (at-least-once delivery).
            log.error(
                    "RabbitMQ confirmed event {}, but its outbox "
                            + "acknowledgement could not be persisted. "
                            + "The publication lease will expire.",
                    event.eventId(),
                    exception);
        }
    }

    private void scheduleRetry(
            ClaimedOutboxEvent event,
            String errorCode) {

        try {
            publicationService.scheduleRetry(
                    event.outboxId(),
                    event.leaseToken(),
                    errorCode);

        } catch (RuntimeException exception) {
            // If retry persistence fails, the lease expiry makes the
            // event eligible for a later dispatcher to reclaim.
            log.error(
                    "Unable to schedule retry for assessment event {} "
                            + "with error code {}. Its lease will expire.",
                    event.eventId(),
                    errorCode,
                    exception);
        }
    }
}