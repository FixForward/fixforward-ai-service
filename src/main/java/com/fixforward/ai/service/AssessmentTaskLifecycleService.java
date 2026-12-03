package com.fixforward.ai.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.ai.domain.entity.AiTask;
import com.fixforward.ai.domain.entity.RepairAssessment;
import com.fixforward.ai.domain.enums.AiTaskStatus;
import com.fixforward.ai.domain.enums.AiTaskType;
import com.fixforward.ai.dto.RepairAssessmentFields;
import com.fixforward.ai.dto.RepairAssessmentResponse;
import com.fixforward.ai.repository.AiTaskRepository;
import com.fixforward.ai.repository.RepairAssessmentRepository;
import com.fixforward.ai.validation.RepairAssessmentResponseValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * Owns independently committed AI task lifecycle transitions.
 *
 * Model calls must happen outside these transactions. Each state transition
 * therefore commits before control returns to the orchestration layer.
 */
@Service
public class AssessmentTaskLifecycleService {

    private final AiTaskRepository aiTaskRepository;
    private final RepairAssessmentRepository repairAssessmentRepository;
    private final AssessmentRetryPolicy retryPolicy;
    private final RepairAssessmentResponseValidator responseValidator;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public AssessmentTaskLifecycleService(
            AiTaskRepository aiTaskRepository,
            RepairAssessmentRepository repairAssessmentRepository,
            AssessmentRetryPolicy retryPolicy,
            RepairAssessmentResponseValidator responseValidator,
            ObjectMapper objectMapper,
            Clock clock) {
        this.aiTaskRepository = aiTaskRepository;
        this.repairAssessmentRepository = repairAssessmentRepository;
        this.retryPolicy = retryPolicy;
        this.responseValidator = responseValidator;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    /**
     * Creates a task if necessary or atomically begins an eligible attempt.
     * Existing task rows are locked to prevent concurrent processing.
     *
     * A completed task is returned unchanged for idempotent handling.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AiTask startAttempt(UUID repairRequestId) {
        if (repairRequestId == null) {
            throw new IllegalArgumentException(
                    "Repair request ID must not be null.");
        }

        AiTask task = aiTaskRepository
                .findByRepairRequestIdAndTaskTypeForUpdate(
                        repairRequestId,
                        AiTaskType.REPAIR_ASSESSMENT)
                .orElseGet(() -> new AiTask(
                        repairRequestId,
                        AiTaskType.REPAIR_ASSESSMENT));

        if (task.getStatus() == AiTaskStatus.COMPLETED) {
            return task;
        }

        if (task.getStatus() == AiTaskStatus.RETRYING) {
            Instant retryAt = task.getNextRetryAt();

            if (retryAt == null || clock.instant().isBefore(retryAt)) {
                throw new AssessmentRetryNotDueException();
            }
        } else if (task.getStatus() != AiTaskStatus.PENDING) {
            throw new IllegalStateException(
                    "The assessment task cannot start another attempt in its current state.");
        }

        task.markProcessing(clock.instant());
        return aiTaskRepository.saveAndFlush(task);
    }

    /**
     * Persists either RETRYING with a due time or terminal FAILED status.
     * The configured maximum includes the initial attempt.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AiTask recordFailure(UUID taskId, String errorCode) {
        if (taskId == null) {
            throw new IllegalArgumentException(
                    "AI task ID must not be null.");
        }

        AiTask task = aiTaskRepository.findByIdForUpdate(taskId)
                .orElseThrow(() -> new IllegalStateException(
                        "AI task was not found while recording failure."));

        if (task.getStatus() != AiTaskStatus.PROCESSING) {
            throw new IllegalStateException(
                    "Only a processing task can record an attempt failure.");
        }

        Instant failureTime = clock.instant();

        if (retryPolicy.hasAttemptsRemaining(task.getAttemptCount())) {
            Instant nextRetryAt = retryPolicy.nextRetryAt(
                    failureTime,
                    task.getAttemptCount());

            task.scheduleRetry(nextRetryAt, errorCode);
        } else {
            task.markFailed(failureTime, errorCode);
        }

        return aiTaskRepository.saveAndFlush(task);
    }

    /**
     * Saves the assessment and marks its task completed in one transaction.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public RepairAssessmentResponse completeAttempt(
            RepairAssessmentResponse response,
            JsonNode assessmentPayload) {

        if (response == null || assessmentPayload == null) {
            throw new IllegalArgumentException(
                    "Assessment response and payload are required.");
        }

        AiTask task = aiTaskRepository.findByIdForUpdate(response.aiTaskId())
                .orElseThrow(() -> new IllegalStateException(
                        "AI task was not found while completing assessment."));

        if (task.getStatus() != AiTaskStatus.PROCESSING) {
            throw new IllegalStateException(
                    "Only a processing task can be completed.");
        }

        if (!task.getRepairRequestId().equals(response.repairRequestId())) {
            throw new IllegalArgumentException(
                    "Assessment request ID does not match its AI task.");
        }

        RepairAssessment assessment = new RepairAssessment(
                task,
                response.schemaVersion(),
                assessmentPayload,
                response.generatedAt());

        repairAssessmentRepository.save(assessment);

        task.markCompleted(clock.instant());
        aiTaskRepository.saveAndFlush(task);

        return response;
    }

    /**
     * Reads a completed assessment without starting another model attempt.
     */
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public RepairAssessmentResponse loadCompletedAssessment(UUID taskId) {
        AiTask task = aiTaskRepository.findById(taskId)
                .orElseThrow(() -> new IllegalStateException(
                        "AI task was not found."));

        if (task.getStatus() != AiTaskStatus.COMPLETED) {
            throw new IllegalStateException(
                    "Only a completed task can return a persisted assessment.");
        }

        RepairAssessment storedAssessment = repairAssessmentRepository
                .findByAiTask_Id(task.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Completed AI task has no persisted assessment."));

        try {
            RepairAssessmentFields fields = objectMapper.treeToValue(
                    storedAssessment.getAssessmentPayload(),
                    RepairAssessmentFields.class);

            responseValidator.validateFields(fields);

            RepairAssessmentResponse response = new RepairAssessmentResponse(
                    task.getId(),
                    task.getRepairRequestId(),
                    storedAssessment.getSchemaVersion(),
                    storedAssessment.getGeneratedAt(),
                    fields);

            responseValidator.validateResponse(response);
            return response;

        } catch (JsonProcessingException | IllegalArgumentException exception) {
            throw new InvalidRepairAssessmentResponseException(
                    "Persisted repair assessment could not be read or validated.",
                    exception);
        }
    }
}