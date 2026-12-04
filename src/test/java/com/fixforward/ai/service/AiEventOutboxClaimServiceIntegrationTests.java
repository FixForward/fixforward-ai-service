package com.fixforward.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fixforward.ai.domain.entity.AiEventOutbox;
import com.fixforward.ai.domain.enums.AiEventOutboxStatus;
import com.fixforward.ai.repository.AiEventOutboxRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class AiEventOutboxClaimServiceIntegrationTests {

    @Autowired
    private AiEventOutboxRepository repository;

    @Autowired
    private AiEventOutboxClaimService claimService;

    private UUID eventId;

    @AfterEach
    void cleanUp() {
        if (eventId != null) {
            repository.findByEventId(eventId)
                    .ifPresent(repository::delete);
        }
    }

    @Test
    void commitsPublicationLeaseBeforeReturningClaimedEvent() {
        eventId = UUID.randomUUID();

        UUID correlationId = UUID.randomUUID();
        Instant occurredAt = Instant.now();

        ObjectMapper mapper = new ObjectMapper();

        ObjectNode data = mapper.createObjectNode()
                .put("repairRequestId", correlationId.toString());

        ObjectNode envelope = mapper.createObjectNode()
                .put("eventId", eventId.toString())
                .put("eventName", "AIRepairAssessmentCompleted")
                .put("schemaVersion", 1)
                .put("occurredAt", occurredAt.toString())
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
                occurredAt,
                envelope,
                occurredAt.minusSeconds(5));

        repository.saveAndFlush(event);

        var claimedEvents = claimService.claimDueEvents();

        assertTrue(
                claimedEvents.stream()
                        .anyMatch(claimed -> claimed.eventId().equals(eventId)));

        AiEventOutbox persisted = repository.findByEventId(eventId)
                .orElseThrow();

        assertEquals(AiEventOutboxStatus.PUBLISHING, persisted.getStatus());
        assertEquals(1, persisted.getPublishAttempts());
        assertNotNull(persisted.getLockedUntil());
        assertNull(persisted.getPublishedAt());

        var claimed = claimedEvents.stream()
                .filter(candidate -> candidate.eventId().equals(eventId))
                .findFirst()
                .orElseThrow();

        assertEquals(eventId, claimed.eventId());
        assertEquals(persisted.getLeaseToken(), claimed.leaseToken());
        assertEquals(1, claimed.publishAttempt());
        assertTrue(claimed.payloadJson().contains(eventId.toString()));
    }
}