package com.fixforward.ai.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fixforward.ai.domain.entity.AiEventOutbox;
import com.fixforward.ai.domain.enums.AiEventOutboxStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class AiEventOutboxPersistenceIntegrationTests {

    @Autowired
    private AiEventOutboxRepository outboxRepository;

    @PersistenceContext
    private EntityManager entityManager;

    private UUID eventId;

    @AfterEach
    void cleanUp() {
        if (eventId != null) {
            outboxRepository.findByEventId(eventId)
                    .ifPresent(outboxRepository::delete);
        }
    }

    @Test
    void persistsAndReloadsOutboxEventUsingV4Schema() {
        eventId = UUID.randomUUID();

        UUID repairRequestId = UUID.randomUUID();
        UUID aiTaskId = UUID.randomUUID();
        UUID assessmentId = UUID.randomUUID();

        Instant occurredAt = Instant.parse("2026-12-04T10:30:00Z");

        ObjectMapper objectMapper = new ObjectMapper();

        ObjectNode assessment = objectMapper.createObjectNode()
                .put("faultSummary", "The appliance stops during the wash cycle.")
                .put("urgency", "MODERATE");

        ObjectNode data = objectMapper.createObjectNode()
                .put("repairRequestId", repairRequestId.toString())
                .put("aiTaskId", aiTaskId.toString())
                .put("assessmentId", assessmentId.toString())
                .set("assessment", assessment);

        ObjectNode envelope = objectMapper.createObjectNode()
                .put("eventId", eventId.toString())
                .put("eventName", "AIRepairAssessmentCompleted")
                .put("schemaVersion", 1)
                .put("occurredAt", occurredAt.toString())
                .put("producer", "fixforward-ai-service")
                .put("correlationId", repairRequestId.toString())
                .set("data", data);

        AiEventOutbox event = new AiEventOutbox(
                eventId,
                "AIRepairAssessmentCompleted",
                "ai.repair-assessment.completed.v1",
                1,
                "fixforward-ai-service",
                repairRequestId,
                occurredAt,
                envelope,
                occurredAt);

        AiEventOutbox saved = outboxRepository.saveAndFlush(event);

        assertNotNull(saved.getId());

        entityManager.clear();

        AiEventOutbox loaded = outboxRepository.findByEventId(eventId)
                .orElseThrow();

        assertEquals(eventId, loaded.getEventId());
        assertEquals("AIRepairAssessmentCompleted", loaded.getEventName());
        assertEquals(
                "ai.repair-assessment.completed.v1",
                loaded.getRoutingKey());
        assertEquals(1, loaded.getSchemaVersion());
        assertEquals("fixforward-ai-service", loaded.getProducer());
        assertEquals(repairRequestId, loaded.getCorrelationId());
        assertEquals(occurredAt, loaded.getOccurredAt());

        assertEquals(AiEventOutboxStatus.PENDING, loaded.getStatus());
        assertEquals(0, loaded.getPublishAttempts());
        assertEquals(occurredAt, loaded.getNextAttemptAt());

        assertEquals(
                "AIRepairAssessmentCompleted",
                loaded.getEventPayload().get("eventName").asText());

        assertEquals(
                repairRequestId.toString(),
                loaded.getEventPayload()
                        .get("data")
                        .get("repairRequestId")
                        .asText());

        assertEquals(
                "The appliance stops during the wash cycle.",
                loaded.getEventPayload()
                        .get("data")
                        .get("assessment")
                        .get("faultSummary")
                        .asText());

        assertNotNull(loaded.getCreatedAt());
        assertNotNull(loaded.getUpdatedAt());
    }
}