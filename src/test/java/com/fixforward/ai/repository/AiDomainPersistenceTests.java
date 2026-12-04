package com.fixforward.ai.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fixforward.ai.domain.entity.AiTask;
import com.fixforward.ai.domain.entity.RepairAssessment;
import com.fixforward.ai.domain.enums.AiTaskStatus;
import com.fixforward.ai.domain.enums.AiTaskType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class AiDomainPersistenceTests {

    @Autowired
    private AiTaskRepository aiTaskRepository;

    @Autowired
    private RepairAssessmentRepository repairAssessmentRepository;

    @Autowired
    private EntityManager entityManager;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void persistsAndRetrievesAiTask() {
        UUID repairRequestId = UUID.randomUUID();

        AiTask task = new AiTask(
                repairRequestId,
                AiTaskType.REPAIR_ASSESSMENT);

        AiTask saved = aiTaskRepository.saveAndFlush(task);

        assertNotNull(saved.getId());
        assertNotNull(saved.getCreatedAt());
        assertNotNull(saved.getUpdatedAt());
        assertEquals(AiTaskStatus.PENDING, saved.getStatus());
        assertEquals(0, saved.getAttemptCount());

        entityManager.clear();

        AiTask retrieved = aiTaskRepository
                .findByRepairRequestIdAndTaskType(
                        repairRequestId,
                        AiTaskType.REPAIR_ASSESSMENT)
                .orElseThrow();

        assertEquals(saved.getId(), retrieved.getId());
        assertEquals(repairRequestId, retrieved.getRepairRequestId());
        assertEquals(AiTaskType.REPAIR_ASSESSMENT, retrieved.getTaskType());
        assertEquals(AiTaskStatus.PENDING, retrieved.getStatus());

        assertTrue(aiTaskRepository.existsByRepairRequestIdAndTaskType(
                repairRequestId,
                AiTaskType.REPAIR_ASSESSMENT));
    }

    @Test
    void persistsAndRetrievesJsonbRepairAssessment() {
        AiTask task = aiTaskRepository.saveAndFlush(
                new AiTask(
                        UUID.randomUUID(),
                        AiTaskType.REPAIR_ASSESSMENT));

        ObjectNode payload = objectMapper.createObjectNode()
                .put("faultSummary", "The appliance is not draining.")
                .put("confidence", 0.87)
                .put("safetyWarning", true);

        payload.putArray("possibleCauses")
                .add("Blocked drain hose")
                .add("Drain pump obstruction");

        Instant generatedAt = Instant.parse("2026-12-04T00:00:00Z");

        RepairAssessment assessment = new RepairAssessment(
                task,
                "1",
                payload,
                generatedAt);

        RepairAssessment saved =
                repairAssessmentRepository.saveAndFlush(assessment);

        assertNotNull(saved.getId());
        assertNotNull(saved.getCreatedAt());

        UUID taskId = task.getId();
        UUID assessmentId = saved.getId();

        entityManager.clear();

        RepairAssessment retrieved = repairAssessmentRepository
                .findByAiTask_Id(taskId)
                .orElseThrow();

        assertEquals(assessmentId, retrieved.getId());
        assertEquals("1", retrieved.getSchemaVersion());
        assertEquals(generatedAt, retrieved.getGeneratedAt());

        assertEquals(
                "The appliance is not draining.",
                retrieved.getAssessmentPayload()
                        .get("faultSummary").asText());

        assertEquals(
                0.87,
                retrieved.getAssessmentPayload()
                        .get("confidence").asDouble(),
                0.0001);

        assertTrue(
                retrieved.getAssessmentPayload()
                        .get("safetyWarning").asBoolean());

        assertEquals(
                2,
                retrieved.getAssessmentPayload()
                        .get("possibleCauses").size());
    }

    @Test
    void rejectsDuplicateTaskForSameRepairRequestAndTaskType() {
        UUID repairRequestId = UUID.randomUUID();

        AiTask first = new AiTask(
                repairRequestId,
                AiTaskType.REPAIR_ASSESSMENT);

        aiTaskRepository.saveAndFlush(first);

        AiTask duplicate = new AiTask(
                repairRequestId,
                AiTaskType.REPAIR_ASSESSMENT);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> aiTaskRepository.saveAndFlush(duplicate));
    }

    @Test
    void rejectsMultipleAssessmentsForSameAiTask() {
        AiTask task = aiTaskRepository.saveAndFlush(
                new AiTask(
                        UUID.randomUUID(),
                        AiTaskType.REPAIR_ASSESSMENT));

        ObjectNode firstPayload = objectMapper.createObjectNode()
                .put("faultSummary", "First validated assessment.");

        ObjectNode secondPayload = objectMapper.createObjectNode()
                .put("faultSummary", "Duplicate assessment.");

        RepairAssessment first = new RepairAssessment(
                task,
                "1",
                firstPayload,
                Instant.parse("2026-12-04T00:00:00Z"));

        repairAssessmentRepository.saveAndFlush(first);

        RepairAssessment duplicate = new RepairAssessment(
                task,
                "1",
                secondPayload,
                Instant.parse("2026-12-04T00:01:00Z"));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repairAssessmentRepository.saveAndFlush(duplicate));
    }
}