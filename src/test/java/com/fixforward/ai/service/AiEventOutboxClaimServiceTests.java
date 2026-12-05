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
import java.lang.reflect.Field;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

class AiEventOutboxClaimServiceTests {

    private static final Instant NOW =
            Instant.parse("2026-12-04T12:00:00Z");

    private AiEventOutboxRepository repository;
    private AiEventOutboxClaimService claimService;

    @BeforeEach
    void setUp() {
        repository = mock(AiEventOutboxRepository.class);

        claimService = new AiEventOutboxClaimService(
                repository,
                new ObjectMapper(),
                Clock.fixed(NOW, ZoneOffset.UTC),
                25,
                Duration.ofSeconds(60));
    }

    @Test
    void claimsEventsAndReturnsSerializedImmutableDispatcherInput() {
        AiEventOutbox event = newEvent();

        when(repository.findDueForUpdateSkipLocked(NOW, 25))
                .thenReturn(List.of(event));

        List<AiEventOutboxClaimService.ClaimedOutboxEvent> result =
                claimService.claimDueEvents();

        assertEquals(1, result.size());

        var claimed = result.getFirst();

        assertEquals(event.getId(), claimed.outboxId());
        assertEquals(event.getEventId(), claimed.eventId());
        assertEquals(event.getLeaseToken(), claimed.leaseToken());
        assertEquals(
                "ai.repair-assessment.completed.v1",
                claimed.routingKey());
        assertEquals(1, claimed.publishAttempt());

        assertTrue(claimed.payloadJson().contains(
                "AIRepairAssessmentCompleted"));

        assertEquals(AiEventOutboxStatus.PUBLISHING, event.getStatus());
        assertEquals(1, event.getPublishAttempts());
        assertEquals(NOW.plusSeconds(60), event.getLockedUntil());

        verify(repository).saveAllAndFlush(anyList());
    }

    @Test
    void returnsEmptyListWhenNoEventsAreDue() {
        when(repository.findDueForUpdateSkipLocked(NOW, 25))
                .thenReturn(List.of());

        List<AiEventOutboxClaimService.ClaimedOutboxEvent> result =
                claimService.claimDueEvents();

        assertTrue(result.isEmpty());
        verify(repository, never()).saveAllAndFlush(anyList());
    }

    @Test
    void rejectsNonPositiveBatchSize() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AiEventOutboxClaimService(
                        repository,
                        new ObjectMapper(),
                        Clock.fixed(NOW, ZoneOffset.UTC),
                        0,
                        Duration.ofSeconds(60)));
    }

    @Test
    void rejectsNonPositiveLeaseDuration() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AiEventOutboxClaimService(
                        repository,
                        new ObjectMapper(),
                        Clock.fixed(NOW, ZoneOffset.UTC),
                        25,
                        Duration.ZERO));
    }

    private AiEventOutbox newEvent() {
        UUID eventId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();

        ObjectNode data = new ObjectMapper().createObjectNode()
                .put("repairRequestId", correlationId.toString());

        ObjectNode envelope = new ObjectMapper().createObjectNode()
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

        assignOutboxId(event, UUID.randomUUID());
        return event;
    }

    /**
     * Simulates the ID assigned by PostgreSQL when the row is persisted.
     */
    private static void assignOutboxId(AiEventOutbox event, UUID id) {
        try {
            Field field = AiEventOutbox.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(event, id);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(
                    "Unable to assign test outbox ID.",
                    exception);
        }
    }
}