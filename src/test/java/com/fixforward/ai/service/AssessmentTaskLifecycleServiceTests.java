package com.fixforward.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.ai.domain.entity.AiEventOutbox;
import com.fixforward.ai.domain.entity.AiTask;
import com.fixforward.ai.domain.enums.AiAssessmentFailureStage;
import com.fixforward.ai.domain.enums.AiTaskStatus;
import com.fixforward.ai.domain.enums.AiTaskType;
import com.fixforward.ai.repository.AiEventOutboxRepository;
import com.fixforward.ai.repository.AiTaskRepository;
import com.fixforward.ai.repository.RepairAssessmentRepository;
import com.fixforward.ai.validation.RepairAssessmentResponseValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AssessmentTaskLifecycleServiceTests {

    private static final UUID REPAIR_REQUEST_ID =
            UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    private static final UUID AI_TASK_ID =
            UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    private static final Instant NOW =
            Instant.parse("2026-12-04T04:00:00Z");

    private AiTaskRepository aiTaskRepository;
    private RepairAssessmentRepository assessmentRepository;
    private AiEventOutboxRepository outboxRepository;
    private AssessmentTaskLifecycleService lifecycleService;

    @BeforeEach
    void setUp() {
        aiTaskRepository = mock(AiTaskRepository.class);

        assessmentRepository = mock(RepairAssessmentRepository.class);
        outboxRepository = mock(AiEventOutboxRepository.class);

        AssessmentRetryPolicy retryPolicy = new AssessmentRetryPolicy(
                3,
                Duration.ofSeconds(30),
                Duration.ofMinutes(5));

        ObjectMapper objectMapper = new ObjectMapper();

        lifecycleService = new AssessmentTaskLifecycleService(
                aiTaskRepository,
                assessmentRepository,
                outboxRepository,
                new AiAssessmentEventFactory(objectMapper),
                retryPolicy,
                mock(RepairAssessmentResponseValidator.class),
                objectMapper,
                Clock.fixed(NOW, ZoneOffset.UTC));

        when(aiTaskRepository.saveAndFlush(any(AiTask.class)))
                .thenAnswer(invocation -> {
                    AiTask task = invocation.getArgument(0);
                    assignTaskId(task, AI_TASK_ID);
                    return task;
                });
    }

    @Test
    void createsAndStartsNewTask() {
        when(aiTaskRepository.findByRepairRequestIdAndTaskTypeForUpdate(
                REPAIR_REQUEST_ID,
                AiTaskType.REPAIR_ASSESSMENT))
                .thenReturn(Optional.empty());

        AiTask task = lifecycleService.startAttempt(REPAIR_REQUEST_ID);

        assertEquals(AI_TASK_ID, task.getId());
        assertEquals(AiTaskStatus.PROCESSING, task.getStatus());
        assertEquals(1, task.getAttemptCount());
        assertEquals(NOW, task.getLastAttemptAt());

        verify(aiTaskRepository).saveAndFlush(task);
    }

    @Test
    void rejectsRetryBeforeScheduledTime() {
        AiTask task = new AiTask(REPAIR_REQUEST_ID, AiTaskType.REPAIR_ASSESSMENT);
        task.markProcessing(NOW.minusSeconds(60));
        task.scheduleRetry(NOW.plusSeconds(30), "AI_PROVIDER_ERROR");
        assignTaskId(task, AI_TASK_ID);

        when(aiTaskRepository.findByRepairRequestIdAndTaskTypeForUpdate(
                REPAIR_REQUEST_ID,
                AiTaskType.REPAIR_ASSESSMENT))
                .thenReturn(Optional.of(task));

        assertThrows(
                AssessmentRetryNotDueException.class,
                () -> lifecycleService.startAttempt(REPAIR_REQUEST_ID));

        assertEquals(AiTaskStatus.RETRYING, task.getStatus());
        assertEquals(1, task.getAttemptCount());
        verify(aiTaskRepository, never()).saveAndFlush(any(AiTask.class));
    }

    @Test
    void dueRetryReusesSameTaskAndIncrementsAttemptCount() {
        AiTask task = new AiTask(REPAIR_REQUEST_ID, AiTaskType.REPAIR_ASSESSMENT);
        task.markProcessing(NOW.minusSeconds(60));
        task.scheduleRetry(NOW, "AI_PROVIDER_ERROR");
        assignTaskId(task, AI_TASK_ID);

        when(aiTaskRepository.findByRepairRequestIdAndTaskTypeForUpdate(
                REPAIR_REQUEST_ID,
                AiTaskType.REPAIR_ASSESSMENT))
                .thenReturn(Optional.of(task));

        AiTask retry = lifecycleService.startAttempt(REPAIR_REQUEST_ID);

        assertSame(task, retry);
        assertEquals(AI_TASK_ID, retry.getId());
        assertEquals(AiTaskStatus.PROCESSING, retry.getStatus());
        assertEquals(2, retry.getAttemptCount());
        assertNull(retry.getNextRetryAt());
        assertNull(retry.getLastErrorCode());
    }

    @Test
    void completedTaskIsReturnedWithoutStartingAnotherAttempt() {
        AiTask task = new AiTask(REPAIR_REQUEST_ID, AiTaskType.REPAIR_ASSESSMENT);
        task.markProcessing(NOW.minusSeconds(60));
        task.markCompleted(NOW.minusSeconds(30));
        assignTaskId(task, AI_TASK_ID);

        when(aiTaskRepository.findByRepairRequestIdAndTaskTypeForUpdate(
                REPAIR_REQUEST_ID,
                AiTaskType.REPAIR_ASSESSMENT))
                .thenReturn(Optional.of(task));

        AiTask result = lifecycleService.startAttempt(REPAIR_REQUEST_ID);

        assertSame(task, result);
        assertEquals(AiTaskStatus.COMPLETED, result.getStatus());
        assertEquals(1, result.getAttemptCount());
        verify(aiTaskRepository, never()).saveAndFlush(any(AiTask.class));
    }

    @Test
    void rejectsProcessingAndFailedTasks() {
        AiTask processing = new AiTask(
                REPAIR_REQUEST_ID, AiTaskType.REPAIR_ASSESSMENT);
        processing.markProcessing(NOW);
        assignTaskId(processing, AI_TASK_ID);

        when(aiTaskRepository.findByRepairRequestIdAndTaskTypeForUpdate(
                REPAIR_REQUEST_ID, AiTaskType.REPAIR_ASSESSMENT))
                .thenReturn(Optional.of(processing));

        assertThrows(
                IllegalStateException.class,
                () -> lifecycleService.startAttempt(REPAIR_REQUEST_ID));

        AiTask failed = new AiTask(
                REPAIR_REQUEST_ID, AiTaskType.REPAIR_ASSESSMENT);
        failed.markProcessing(NOW.minusSeconds(60));
        failed.markFailed(NOW.minusSeconds(30), "AI_PROVIDER_ERROR");

        when(aiTaskRepository.findByRepairRequestIdAndTaskTypeForUpdate(
                REPAIR_REQUEST_ID, AiTaskType.REPAIR_ASSESSMENT))
                .thenReturn(Optional.of(failed));

        assertThrows(
                IllegalStateException.class,
                () -> lifecycleService.startAttempt(REPAIR_REQUEST_ID));

        verify(aiTaskRepository, never()).saveAndFlush(any(AiTask.class));
    }

    @Test
    void recordsRetryWhenAttemptsRemain() {
        AiTask task = new AiTask(REPAIR_REQUEST_ID, AiTaskType.REPAIR_ASSESSMENT);
        task.markProcessing(NOW.minusSeconds(10));
        assignTaskId(task, AI_TASK_ID);

        when(aiTaskRepository.findByIdForUpdate(AI_TASK_ID))
                .thenReturn(Optional.of(task));

        AiTask result = lifecycleService.recordFailure(
                AI_TASK_ID,
                "AI_PROVIDER_ERROR",
                AiAssessmentFailureStage.PROVIDER_CALL);

        assertSame(task, result);
        assertEquals(AiTaskStatus.RETRYING, result.getStatus());
        assertEquals(1, result.getAttemptCount());
        assertEquals(NOW.plusSeconds(30), result.getNextRetryAt());
        assertEquals("AI_PROVIDER_ERROR", result.getLastErrorCode());
        assertNull(result.getFailedAt());

        verify(outboxRepository, never())
                .saveAndFlush(any(AiEventOutbox.class));
    }

    @Test
    void marksTaskFailedWhenMaximumAttemptsAreExhausted() {
        AiTask task = new AiTask(REPAIR_REQUEST_ID, AiTaskType.REPAIR_ASSESSMENT);

        task.markProcessing(NOW.minusSeconds(180));
        task.scheduleRetry(NOW.minusSeconds(120), "AI_PROVIDER_ERROR");
        task.markProcessing(NOW.minusSeconds(120));
        task.scheduleRetry(NOW.minusSeconds(60), "AI_PROVIDER_ERROR");
        task.markProcessing(NOW);

        assignTaskId(task, AI_TASK_ID);

        when(aiTaskRepository.findByIdForUpdate(AI_TASK_ID))
                .thenReturn(Optional.of(task));

        AiTask result = lifecycleService.recordFailure(
                AI_TASK_ID,
                "INVALID_AI_RESPONSE",
                AiAssessmentFailureStage.STRUCTURED_OUTPUT);

        assertEquals(AiTaskStatus.FAILED, result.getStatus());
        assertEquals(3, result.getAttemptCount());
        assertEquals(NOW, result.getFailedAt());
        assertNull(result.getNextRetryAt());
        assertEquals("INVALID_AI_RESPONSE", result.getLastErrorCode());

        verify(outboxRepository)
                .saveAndFlush(any(AiEventOutbox.class));
    }

    private static void assignTaskId(AiTask task, UUID id) {
        try {
            Field field = AiTask.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(task, id);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("Unable to assign test AI task ID.", exception);
        }
    }
}