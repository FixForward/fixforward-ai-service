package com.fixforward.ai.domain.entity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fixforward.ai.domain.enums.AiEventOutboxStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AiEventOutboxEntityTests {

    private static final UUID EVENT_ID =
            UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    private static final UUID REPAIR_REQUEST_ID =
            UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    private static final Instant NOW =
            Instant.parse("2026-12-04T10:00:00Z");

    private static final Instant DUE_AT = NOW.minusSeconds(5);

    private static final Instant LEASE_UNTIL = NOW.plusSeconds(30);

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void createsPendingEventWithImmutablePayloadSnapshot() {
        ObjectNode originalPayload = payload();
        AiEventOutbox event = newEvent(originalPayload);

        originalPayload.put("eventName", "ChangedOutsideEntity");

        assertEquals(EVENT_ID, event.getEventId());
        assertEquals("AIRepairAssessmentCompleted", event.getEventName());
        assertEquals("ai.repair-assessment.completed.v1", event.getRoutingKey());
        assertEquals(1, event.getSchemaVersion());
        assertEquals("fixforward-ai-service", event.getProducer());
        assertEquals(REPAIR_REQUEST_ID, event.getCorrelationId());
        assertEquals(NOW, event.getOccurredAt());
        assertEquals(AiEventOutboxStatus.PENDING, event.getStatus());
        assertEquals(0, event.getPublishAttempts());
        assertEquals(DUE_AT, event.getNextAttemptAt());
        assertEquals(
                "AIRepairAssessmentCompleted",
                event.getEventPayload().get("eventName").asText());

        ObjectNode returnedPayload = (ObjectNode) event.getEventPayload();
        returnedPayload.put("eventName", "ChangedReturnedPayload");

        assertEquals(
                "AIRepairAssessmentCompleted",
                event.getEventPayload().get("eventName").asText());
    }

    @Test
    void rejectsMissingEventId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AiEventOutbox(
                        null,
                        "AIRepairAssessmentCompleted",
                        "ai.repair-assessment.completed.v1",
                        1,
                        "fixforward-ai-service",
                        REPAIR_REQUEST_ID,
                        NOW,
                        payload(),
                        DUE_AT));
    }

    @Test
    void rejectsInvalidSchemaVersion() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AiEventOutbox(
                        EVENT_ID,
                        "AIRepairAssessmentCompleted",
                        "ai.repair-assessment.completed.v1",
                        0,
                        "fixforward-ai-service",
                        REPAIR_REQUEST_ID,
                        NOW,
                        payload(),
                        DUE_AT));
    }

    @Test
    void rejectsNonObjectPayload() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AiEventOutbox(
                        EVENT_ID,
                        "AIRepairAssessmentCompleted",
                        "ai.repair-assessment.completed.v1",
                        1,
                        "fixforward-ai-service",
                        REPAIR_REQUEST_ID,
                        NOW,
                        objectMapper.createArrayNode(),
                        DUE_AT));
    }

    @Test
    void claimsDueEventAndIncrementsPublicationAttempt() {
        AiEventOutbox event = newEvent();

        event.markPublishing(NOW, LEASE_UNTIL);

        assertEquals(AiEventOutboxStatus.PUBLISHING, event.getStatus());
        assertEquals(1, event.getPublishAttempts());
        assertEquals(LEASE_UNTIL, event.getLockedUntil());
        assertNull(event.getPublishedAt());
    }

    @Test
    void rejectsPendingEventBeforeItsDueTime() {
        AiEventOutbox event = newEvent();

        assertThrows(
                IllegalStateException.class,
                () -> event.markPublishing(
                        DUE_AT.minusSeconds(1),
                        NOW));

        assertEquals(AiEventOutboxStatus.PENDING, event.getStatus());
        assertEquals(0, event.getPublishAttempts());
    }

    @Test
    void allowsReclaimAfterPublicationLeaseExpires() {
        AiEventOutbox event = newEvent();

        event.markPublishing(NOW, LEASE_UNTIL);

        Instant reclaimedAt = LEASE_UNTIL.plusSeconds(1);
        Instant newLeaseUntil = reclaimedAt.plusSeconds(30);

        event.markPublishing(reclaimedAt, newLeaseUntil);

        assertEquals(AiEventOutboxStatus.PUBLISHING, event.getStatus());
        assertEquals(2, event.getPublishAttempts());
        assertEquals(newLeaseUntil, event.getLockedUntil());
    }

    @Test
    void rejectsReclaimWhilePreviousLeaseIsActive() {
        AiEventOutbox event = newEvent();

        event.markPublishing(NOW, LEASE_UNTIL);

        assertThrows(
                IllegalStateException.class,
                () -> event.markPublishing(
                        NOW.plusSeconds(10),
                        NOW.plusSeconds(40)));

        assertEquals(1, event.getPublishAttempts());
        assertEquals(LEASE_UNTIL, event.getLockedUntil());
    }

    @Test
    void successfulPublicationClearsLeaseAndRecordsTimestamp() {
        AiEventOutbox event = newEvent();
        event.markPublishing(NOW, LEASE_UNTIL);

        Instant publishedAt = NOW.plusSeconds(5);
        event.markPublished(event.getLeaseToken(), publishedAt);

        assertEquals(AiEventOutboxStatus.PUBLISHED, event.getStatus());
        assertEquals(publishedAt, event.getPublishedAt());
        assertNull(event.getLockedUntil());
        assertNull(event.getLastErrorCode());
        assertEquals(1, event.getPublishAttempts());

        assertThrows(
                IllegalStateException.class,
                () -> event.markPublishing(
                        publishedAt,
                        publishedAt.plusSeconds(30)));
    }

    @Test
    void publicationFailureSchedulesRetryAndClearsLease() {
        AiEventOutbox event = newEvent();
        event.markPublishing(NOW, LEASE_UNTIL);

        Instant retryAt = NOW.plusSeconds(60);
        event.schedulePublicationRetry(event.getLeaseToken(), retryAt, "broker_unavailable");

        assertEquals(AiEventOutboxStatus.PENDING, event.getStatus());
        assertEquals(1, event.getPublishAttempts());
        assertEquals(retryAt, event.getNextAttemptAt());
        assertNull(event.getLockedUntil());
        assertNull(event.getPublishedAt());
        assertEquals("BROKER_UNAVAILABLE", event.getLastErrorCode());
    }

    @Test
    void defaultsMissingPublicationErrorCodeToSafeValue() {
        AiEventOutbox event = newEvent();
        event.markPublishing(NOW, LEASE_UNTIL);

        event.schedulePublicationRetry(event.getLeaseToken(), NOW.plusSeconds(60), null);

        assertEquals("PUBLISH_FAILED", event.getLastErrorCode());
    }

    @Test
    void rejectsUnsafePublicationErrorCode() {
        AiEventOutbox event = newEvent();
        event.markPublishing(NOW, LEASE_UNTIL);

        assertThrows(
                IllegalArgumentException.class,
                () -> event.schedulePublicationRetry(
                        event.getLeaseToken(),
                        NOW.plusSeconds(60),
                        "raw provider response: secret"));

        assertEquals(AiEventOutboxStatus.PUBLISHING, event.getStatus());
        assertEquals(LEASE_UNTIL, event.getLockedUntil());
    }

    @Test
    void doesNotAllowPublicationWithoutClaimingEvent() {
        AiEventOutbox event = newEvent();

        assertThrows(
                IllegalStateException.class,
                () -> event.markPublished(UUID.randomUUID(), NOW));

        assertThrows(
                IllegalStateException.class,
                () -> event.schedulePublicationRetry(
                        UUID.randomUUID(),
                        NOW.plusSeconds(60),
                        "PUBLISH_FAILED"));
    }


    @Test
    void staleClaimTokenCannotAcknowledgeOrRescheduleReclaimedEvent() {
        AiEventOutbox event = newEvent();

        event.markPublishing(NOW, LEASE_UNTIL);
        UUID firstToken = event.getLeaseToken();

        Instant reclaimedAt = LEASE_UNTIL.plusSeconds(1);

        event.markPublishing(
                reclaimedAt,
                reclaimedAt.plusSeconds(30));

        UUID secondToken = event.getLeaseToken();

        assertNotNull(firstToken);
        assertNotNull(secondToken);
        assertNotEquals(firstToken, secondToken);

        assertThrows(
                IllegalStateException.class,
                () -> event.markPublished(firstToken, reclaimedAt));

        assertThrows(
                IllegalStateException.class,
                () -> event.schedulePublicationRetry(
                        firstToken,
                        reclaimedAt.plusSeconds(60),
                        "PUBLISH_FAILED"));

        assertEquals(AiEventOutboxStatus.PUBLISHING, event.getStatus());
        assertEquals(secondToken, event.getLeaseToken());
    }
    private AiEventOutbox newEvent() {
        return newEvent(payload());
    }

    private AiEventOutbox newEvent(ObjectNode eventPayload) {
        return new AiEventOutbox(
                EVENT_ID,
                "AIRepairAssessmentCompleted",
                "ai.repair-assessment.completed.v1",
                1,
                "fixforward-ai-service",
                REPAIR_REQUEST_ID,
                NOW,
                eventPayload,
                DUE_AT);
    }

    private ObjectNode payload() {
        return objectMapper.createObjectNode()
                .put("eventId", EVENT_ID.toString())
                .put("eventName", "AIRepairAssessmentCompleted")
                .put("schemaVersion", 1);
    }
}