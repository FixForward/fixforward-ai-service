package com.fixforward.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fixforward.ai.domain.entity.AiEventOutbox;
import com.fixforward.ai.domain.entity.AiTask;
import com.fixforward.ai.domain.entity.RepairAssessment;
import com.fixforward.ai.domain.enums.AiAssessmentFailureStage;
import com.fixforward.ai.domain.enums.AiTaskStatus;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * Builds versioned assessment event envelopes for the transactional outbox.
 *
 * This component does not publish messages to RabbitMQ.
 */
@Component
public class AiAssessmentEventFactory {

    private static final int EVENT_SCHEMA_VERSION = 1;
    private static final String PRODUCER = "fixforward-ai-service";

    private static final String COMPLETED_EVENT =
            "AIRepairAssessmentCompleted";

    private static final String COMPLETED_ROUTING_KEY =
            "ai.repair-assessment.completed.v1";

    private static final String FAILED_EVENT =
            "AIRepairAssessmentFailed";

    private static final String FAILED_ROUTING_KEY =
            "ai.repair-assessment.failed.v1";

    private final ObjectMapper objectMapper;

    public AiAssessmentEventFactory(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * Creates a completion event using the persisted assessment identity
     * and validated JSON assessment payload.
     */
    public AiEventOutbox createCompletedEvent(
            AiTask task,
            RepairAssessment assessment,
            Instant occurredAt) {

        if (task == null
                || task.getStatus() != AiTaskStatus.COMPLETED
                || task.getId() == null) {
            throw new IllegalArgumentException(
                    "A persisted completed AI task is required.");
        }

        if (assessment == null
                || assessment.getId() == null
                || assessment.getAiTask() == null
                || !task.getId().equals(assessment.getAiTask().getId())) {
            throw new IllegalArgumentException(
                    "A persisted assessment belonging to the completed task is required.");
        }

        if (occurredAt == null) {
            throw new IllegalArgumentException(
                    "Event occurrence timestamp must not be null.");
        }

        ObjectNode data = objectMapper.createObjectNode();

        data.put("repairRequestId", task.getRepairRequestId().toString());
        data.put("aiTaskId", task.getId().toString());
        data.put("assessmentId", assessment.getId().toString());
        data.put("assessmentSchemaVersion", assessment.getSchemaVersion());
        data.set("assessment", assessment.getAssessmentPayload());

        return createOutboxEvent(
                COMPLETED_EVENT,
                COMPLETED_ROUTING_KEY,
                task.getRepairRequestId(),
                occurredAt,
                data);
    }

    /**
     * Creates a terminal failure event. RETRYING states cannot emit
     * failure events because only FAILED tasks are accepted here.
     */
    public AiEventOutbox createFailedEvent(
            AiTask task,
            AiAssessmentFailureStage failureStage,
            int maxAttempts) {

        if (task == null
                || task.getStatus() != AiTaskStatus.FAILED
                || task.getId() == null
                || task.getFailedAt() == null) {
            throw new IllegalArgumentException(
                    "A persisted terminally failed AI task is required.");
        }

        if (failureStage == null) {
            throw new IllegalArgumentException(
                    "Assessment failure stage must not be null.");
        }

        if (maxAttempts < 1
                || task.getAttemptCount() < 1
                || task.getAttemptCount() < maxAttempts) {
            throw new IllegalArgumentException(
                    "A terminal failure must have exhausted the configured attempts.");
        }

        if (task.getLastErrorCode() == null
                || task.getLastErrorCode().isBlank()) {
            throw new IllegalArgumentException(
                    "A stable failure code is required.");
        }

        Instant failedAt = task.getFailedAt();

        ObjectNode data = objectMapper.createObjectNode();

        data.put("repairRequestId", task.getRepairRequestId().toString());
        data.put("aiTaskId", task.getId().toString());
        data.put("failureCode", task.getLastErrorCode());
        data.put("failureStage", failureStage.name());
        data.put("attemptCount", task.getAttemptCount());
        data.put("maxAttempts", maxAttempts);
        data.put("terminal", true);
        data.put("retryExhaustedAt", failedAt.toString());

        return createOutboxEvent(
                FAILED_EVENT,
                FAILED_ROUTING_KEY,
                task.getRepairRequestId(),
                failedAt,
                data);
    }

    private AiEventOutbox createOutboxEvent(
            String eventName,
            String routingKey,
            UUID correlationId,
            Instant occurredAt,
            ObjectNode data) {

        UUID eventId = UUID.randomUUID();

        ObjectNode envelope = objectMapper.createObjectNode();

        envelope.put("eventId", eventId.toString());
        envelope.put("eventName", eventName);
        envelope.put("schemaVersion", EVENT_SCHEMA_VERSION);
        envelope.put("occurredAt", occurredAt.toString());
        envelope.put("producer", PRODUCER);
        envelope.put("correlationId", correlationId.toString());
        envelope.set("data", data);

        return new AiEventOutbox(
                eventId,
                eventName,
                routingKey,
                EVENT_SCHEMA_VERSION,
                PRODUCER,
                correlationId,
                occurredAt,
                envelope,
                occurredAt);
    }
}