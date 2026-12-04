package com.fixforward.ai.domain.entity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fixforward.ai.domain.enums.AiTaskType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RepairAssessmentEntityTests {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void createsSchemaVersionedAssessmentForTask() {
        AiTask task = newTask();
        ObjectNode payload = objectMapper.createObjectNode()
                .put("faultSummary", "The appliance is not draining.")
                .put("advisory", true);

        Instant generatedAt = Instant.parse("2026-12-04T00:00:00Z");

        RepairAssessment assessment = new RepairAssessment(
                task,
                "1",
                payload,
                generatedAt);

        assertEquals(task, assessment.getAiTask());
        assertEquals("1", assessment.getSchemaVersion());
        assertEquals(payload, assessment.getAssessmentPayload());
        assertEquals(generatedAt, assessment.getGeneratedAt());
    }

    @Test
    void rejectsNullTask() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new RepairAssessment(
                        null,
                        "1",
                        objectPayload(),
                        Instant.now()));
    }

    @Test
    void rejectsBlankSchemaVersion() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new RepairAssessment(
                        newTask(),
                        " ",
                        objectPayload(),
                        Instant.now()));
    }

    @Test
    void rejectsSchemaVersionLongerThanColumnLimit() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new RepairAssessment(
                        newTask(),
                        "V".repeat(33),
                        objectPayload(),
                        Instant.now()));
    }

    @Test
    void rejectsNullPayload() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new RepairAssessment(
                        newTask(),
                        "1",
                        null,
                        Instant.now()));
    }

    @Test
    void rejectsNonObjectJsonPayload() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new RepairAssessment(
                        newTask(),
                        "1",
                        objectMapper.createArrayNode(),
                        Instant.now()));
    }

    @Test
    void rejectsNullGenerationTimestamp() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new RepairAssessment(
                        newTask(),
                        "1",
                        objectPayload(),
                        null));
    }

    @Test
    void assessmentPayloadIsDefensivelyCopied() {
        ObjectNode payload = objectPayload()
                .put("faultSummary", "Initial summary");

        RepairAssessment assessment = new RepairAssessment(
                newTask(),
                "1",
                payload,
                Instant.now());

        payload.put("faultSummary", "Changed outside entity");

        assertEquals(
                "Initial summary",
                assessment.getAssessmentPayload()
                        .get("faultSummary").asText());

        assertNotSame(
                assessment.getAssessmentPayload(),
                assessment.getAssessmentPayload());
    }

    private AiTask newTask() {
        return new AiTask(
                UUID.randomUUID(),
                AiTaskType.REPAIR_ASSESSMENT);
    }

    private ObjectNode objectPayload() {
        return objectMapper.createObjectNode()
                .put("faultSummary", "A sample advisory fault summary.");
    }
}