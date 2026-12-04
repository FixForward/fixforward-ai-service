package com.fixforward.ai.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fixforward.ai.domain.entity.AiEventOutbox;
import com.fixforward.ai.domain.enums.AiEventOutboxStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class AiEventOutboxRepositoryIntegrationTests {

    @Autowired
    private AiEventOutboxRepository outboxRepository;

    @PersistenceContext
    private EntityManager entityManager;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void selectsOnlyDuePendingAndExpiredLeases() {
        Instant now = Instant.now();

        AiEventOutbox duePending =
                newEvent(now.minusSeconds(30));

        AiEventOutbox futurePending =
                newEvent(now.plusSeconds(3600));

        AiEventOutbox expiredLease =
                newEvent(now.minusSeconds(60));

        expiredLease.markPublishing(
                now.minusSeconds(50),
                now.minusSeconds(20));

        AiEventOutbox activeLease =
                newEvent(now.minusSeconds(30));

        activeLease.markPublishing(
                now.minusSeconds(10),
                now.plusSeconds(60));

        AiEventOutbox alreadyPublished =
                newEvent(now.minusSeconds(30));

        alreadyPublished.markPublishing(
                now.minusSeconds(10),
                now.plusSeconds(60));

        alreadyPublished.markPublished(alreadyPublished.getLeaseToken(), now.minusSeconds(5));

        outboxRepository.saveAllAndFlush(List.of(
                duePending,
                futurePending,
                expiredLease,
                activeLease,
                alreadyPublished));

        entityManager.clear();

        List<AiEventOutbox> selected =
                outboxRepository.findDueForUpdateSkipLocked(now, 10);

        List<UUID> selectedIds = selected.stream()
                .map(AiEventOutbox::getEventId)
                .toList();

        assertTrue(selectedIds.contains(duePending.getEventId()));
        assertTrue(selectedIds.contains(expiredLease.getEventId()));

        assertFalse(selectedIds.contains(futurePending.getEventId()));
        assertFalse(selectedIds.contains(activeLease.getEventId()));
        assertFalse(selectedIds.contains(alreadyPublished.getEventId()));

        assertEquals(2, selected.size());
    }

    @Test
    void respectsRequestedBatchSize() {
        Instant now = Instant.now();

        AiEventOutbox first = newEvent(now.minusSeconds(30));
        AiEventOutbox second = newEvent(now.minusSeconds(30));
        AiEventOutbox third = newEvent(now.minusSeconds(30));

        outboxRepository.saveAllAndFlush(List.of(first, second, third));

        entityManager.flush();

        List<AiEventOutbox> selected =
                outboxRepository.findDueForUpdateSkipLocked(now, 2);

        assertEquals(2, selected.size());

        assertTrue(selected.stream().allMatch(
                event -> event.getStatus() == AiEventOutboxStatus.PENDING));
    }

    private AiEventOutbox newEvent(Instant nextAttemptAt) {
        UUID eventId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        Instant occurredAt = Instant.now();

        ObjectNode data = objectMapper.createObjectNode()
                .put("repairRequestId", correlationId.toString());

        ObjectNode envelope = objectMapper.createObjectNode()
                .put("eventId", eventId.toString())
                .put("eventName", "AIRepairAssessmentCompleted")
                .put("schemaVersion", 1)
                .put("occurredAt", occurredAt.toString())
                .put("producer", "fixforward-ai-service")
                .put("correlationId", correlationId.toString())
                .set("data", data);

        return new AiEventOutbox(
                eventId,
                "AIRepairAssessmentCompleted",
                "ai.repair-assessment.completed.v1",
                1,
                "fixforward-ai-service",
                correlationId,
                occurredAt,
                envelope,
                nextAttemptAt);
    }
}