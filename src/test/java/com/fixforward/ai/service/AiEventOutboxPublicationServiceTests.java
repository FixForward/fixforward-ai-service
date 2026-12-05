package com.fixforward.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fixforward.ai.domain.entity.AiEventOutbox;
import com.fixforward.ai.domain.enums.AiEventOutboxStatus;
import com.fixforward.ai.repository.AiEventOutboxRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiEventOutboxPublicationServiceTests {

    private static final Instant NOW =
            Instant.parse("2026-12-04T12:00:00Z");

    private static final UUID OUTBOX_ID =
            UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    private AiEventOutboxRepository repository;
    private AiEventOutboxPublicationService publicationService;

    @BeforeEach
    void setUp() {
        repository = mock(AiEventOutboxRepository.class);

        AiEventOutboxPublicationRetryPolicy retryPolicy =
                new AiEventOutboxPublicationRetryPolicy(
                        Duration.ofSeconds(10),
                        Duration.ofMinutes(5));

        publicationService = new AiEventOutboxPublicationService(
                repository,
                Clock.fixed(NOW, ZoneOffset.UTC),
                retryPolicy);
    }

    @Test
    void marksEventPublishedUsingTheCurrentLeaseToken() {
        AiEventOutbox event = newClaimedEvent();

        when(repository.findByIdForUpdate(OUTBOX_ID))
                .thenReturn(Optional.of(event));

        UUID leaseToken = event.getLeaseToken();

        publicationService.markPublished(OUTBOX_ID, leaseToken);

        assertEquals(AiEventOutboxStatus.PUBLISHED, event.getStatus());
        assertEquals(NOW, event.getPublishedAt());
        assertNull(event.getLockedUntil());
        assertNull(event.getLeaseToken());

        verify(repository).saveAndFlush(event);
    }

    @Test
    void schedulesRetryUsingInitialBackoffAndClearsLease() {
        AiEventOutbox event = newClaimedEvent();

        when(repository.findByIdForUpdate(OUTBOX_ID))
                .thenReturn(Optional.of(event));

        UUID leaseToken = event.getLeaseToken();

        publicationService.scheduleRetry(
                OUTBOX_ID,
                leaseToken,
                "broker_unavailable");

        assertEquals(AiEventOutboxStatus.PENDING, event.getStatus());
        assertEquals(NOW.plusSeconds(10), event.getNextAttemptAt());
        assertEquals("BROKER_UNAVAILABLE", event.getLastErrorCode());
        assertNull(event.getLockedUntil());
        assertNull(event.getLeaseToken());
        assertEquals(1, event.getPublishAttempts());

        verify(repository).saveAndFlush(event);
    }

    @Test
    void stalePublisherCannotMarkReclaimedEventPublished() {
        AiEventOutbox event = newClaimedEvent();
        UUID staleToken = event.getLeaseToken();

        event.markPublishing(
                NOW.plusSeconds(61),
                NOW.plusSeconds(121));

        UUID currentToken = event.getLeaseToken();

        when(repository.findByIdForUpdate(OUTBOX_ID))
                .thenReturn(Optional.of(event));

        assertNotEquals(staleToken, currentToken);

        assertThrows(
                IllegalStateException.class,
                () -> publicationService.markPublished(
                        OUTBOX_ID,
                        staleToken));

        assertEquals(AiEventOutboxStatus.PUBLISHING, event.getStatus());
        assertEquals(currentToken, event.getLeaseToken());

        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void stalePublisherCannotRescheduleReclaimedEvent() {
        AiEventOutbox event = newClaimedEvent();
        UUID staleToken = event.getLeaseToken();

        event.markPublishing(
                NOW.plusSeconds(61),
                NOW.plusSeconds(121));

        UUID currentToken = event.getLeaseToken();

        when(repository.findByIdForUpdate(OUTBOX_ID))
                .thenReturn(Optional.of(event));

        assertThrows(
                IllegalStateException.class,
                () -> publicationService.scheduleRetry(
                        OUTBOX_ID,
                        staleToken,
                        "PUBLISH_FAILED"));

        assertEquals(AiEventOutboxStatus.PUBLISHING, event.getStatus());
        assertEquals(currentToken, event.getLeaseToken());

        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsMissingOutboxRecord() {
        when(repository.findByIdForUpdate(OUTBOX_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                IllegalStateException.class,
                () -> publicationService.markPublished(
                        OUTBOX_ID,
                        UUID.randomUUID()));

        verify(repository, never()).saveAndFlush(any());
    }

    private AiEventOutbox newClaimedEvent() {
        UUID eventId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();

        ObjectMapper mapper = new ObjectMapper();

        ObjectNode data = mapper.createObjectNode()
                .put("repairRequestId", correlationId.toString());

        ObjectNode envelope = mapper.createObjectNode()
                .put("eventId", eventId.toString())
                .put("eventName", "AIRepairAssessmentCompleted")
                .put("schemaVersion", 1)
                .put("occurredAt", NOW.toString())
                .put("producer", "fixforward-ai-service")
                .put("correlationId", correlationId.toString())
                .set("data", data);

        AiEventOutbox event = new AiEventOutbox(
                eventId,
                "AIRepairAssessmentCompleted",
                "ai.repair-assessment.completed.v1",
                1,
                "fixforward-ai-service",
                correlationId,
                NOW,
                envelope,
                NOW.minusSeconds(1));

        event.markPublishing(
                NOW.minusSeconds(1),
                NOW.plusSeconds(60));

        return event;
    }
}