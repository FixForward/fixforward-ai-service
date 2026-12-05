package com.fixforward.ai.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.ai.domain.entity.AiEventOutbox;
import com.fixforward.ai.domain.entity.AiTask;
import com.fixforward.ai.domain.enums.AiAssessmentFailureStage;
import com.fixforward.ai.domain.entity.RepairAssessment;
import com.fixforward.ai.domain.enums.AiTaskStatus;
import com.fixforward.ai.domain.enums.AiTaskType;
import com.fixforward.ai.dto.RepairAssessmentFields;
import com.fixforward.ai.dto.RepairAssessmentResponse;
import com.fixforward.ai.repository.AiEventOutboxRepository;
import com.fixforward.ai.repository.AiTaskRepository;
import com.fixforward.ai.repository.RepairAssessmentRepository;
import com.fixforward.ai.validation.RepairAssessmentResponseValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
    private final AiEventOutboxRepository outboxRepository;
    private final AiAssessmentEventFactory eventFactory;
    private final AssessmentRetryPolicy retryPolicy;
    private final RepairAssessmentResponseValidator responseValidator;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public AssessmentTaskLifecycleService(
            AiTaskRepository aiTaskRepository,
            RepairAssessmentRepository repairAssessmentRepository,
            AiEventOutboxRepository outboxRepository,
            AiAssessmentEventFactory eventFactory,
            AssessmentRetryPolicy retryPolicy,
            RepairAssessmentResponseValidator responseValidator,
            ObjectMapper objectMapper,
            Clock clock) {
        this.aiTaskRepository = aiTaskRepository;
        this.repairAssessmentRepository = repairAssessmentRepository;
        this.outboxRepository = outboxRepository;
        this.eventFactory = eventFactory;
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
     *
     * A failure event is inserted into the transactional outbox only when
     * the task becomes terminally FAILED. Intermediate RETRYING transitions
     * do not emit failure events.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AiTask recordFailure(
            UUID taskId,
            String errorCode,
            AiAssessmentFailureStage failureStage) {

        if (taskId == null) {
            throw new IllegalArgumentException(
                    "AI task ID must not be null.");
        }

        if (failureStage == null) {
            throw new IllegalArgumentException(
                    "Assessment failure stage must not be null.");
        }

        AiTask task = aiTaskRepository.findByIdForUpdate(taskId)
                .orElseThrow(() -> new IllegalStateException(
                        "AI task was not found while recording failure."));

        if (task.getStatus() != AiTaskStatus.PROCESSING) {
            throw new IllegalStateException(
                    "Only a processing task can record an attempt failure.");
        }

        Instant failureTime = clock.instant().truncatedTo(ChronoUnit.MICROS);

        if (retryPolicy.hasAttemptsRemaining(task.getAttemptCount())) {
            Instant nextRetryAt = retryPolicy.nextRetryAt(
                    failureTime,
                    task.getAttemptCount());

            task.scheduleRetry(nextRetryAt, errorCode);

            // Intermediate RETRYING state: no failure event is emitted.
            return aiTaskRepository.saveAndFlush(task);
        }

        task.markFailed(failureTime, errorCode);
        AiTask failedTask = aiTaskRepository.saveAndFlush(task);

        AiEventOutbox failureEvent = eventFactory.createFailedEvent(
                failedTask,
                failureStage,
                retryPolicy.getMaxAttempts());

        // Same transaction as the terminal FAILED state.
        outboxRepository.saveAndFlush(failureEvent);

        return failedTask;
    }

    /**
     * Saves the assessment, completes its task and inserts the completion
     * event into the transactional outbox in one database transaction.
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

        // Flush to obtain the persisted assessment UUID for the event payload.
        repairAssessmentRepository.saveAndFlush(assessment);

        Instant completedAt = clock.instant().truncatedTo(ChronoUnit.MICROS);

        task.markCompleted(completedAt);
        AiTask completedTask = aiTaskRepository.saveAndFlush(task);

        AiEventOutbox completionEvent = eventFactory.createCompletedEvent(
                completedTask,
                assessment,
                completedAt);

        // Assessment, COMPLETED state and event row commit or roll back together.
        outboxRepository.saveAndFlush(completionEvent);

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