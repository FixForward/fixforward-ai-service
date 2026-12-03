package com.fixforward.ai.domain.entity;

import com.fixforward.ai.domain.enums.AiTaskStatus;
import com.fixforward.ai.domain.enums.AiTaskType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AiTaskEntityTests {

    @Test
    void createsPendingRepairAssessmentTask() {
        UUID repairRequestId = UUID.randomUUID();

        AiTask task = new AiTask(
                repairRequestId,
                AiTaskType.REPAIR_ASSESSMENT);

        assertEquals(repairRequestId, task.getRepairRequestId());
        assertEquals(AiTaskType.REPAIR_ASSESSMENT, task.getTaskType());
        assertEquals(AiTaskStatus.PENDING, task.getStatus());
        assertEquals(0, task.getAttemptCount());
        assertNull(task.getNextRetryAt());
        assertNull(task.getCompletedAt());
        assertNull(task.getFailedAt());
    }

    @Test
    void rejectsNullRepairRequestId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AiTask(null, AiTaskType.REPAIR_ASSESSMENT));
    }

    @Test
    void rejectsNullTaskType() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AiTask(UUID.randomUUID(), null));
    }

    @Test
    void processingIncrementsAttemptCount() {
        AiTask task = newTask();
        Instant attemptTime = Instant.parse("2026-12-04T00:00:00Z");

        task.markProcessing(attemptTime);

        assertEquals(AiTaskStatus.PROCESSING, task.getStatus());
        assertEquals(1, task.getAttemptCount());
        assertEquals(attemptTime, task.getLastAttemptAt());
        assertNull(task.getNextRetryAt());
    }

    @Test
    void retryCanOnlyBeScheduledFromProcessing() {
        AiTask task = newTask();

        assertThrows(
                IllegalStateException.class,
                () -> task.scheduleRetry(
                        Instant.parse("2026-12-04T01:00:00Z"),
                        "MODEL_TIMEOUT"));
    }

    @Test
    void retryStoresRetryTimeAndSanitisedErrorCode() {
        AiTask task = newTask();
        task.markProcessing(Instant.parse("2026-12-04T00:00:00Z"));

        Instant retryTime = Instant.parse("2026-12-04T00:05:00Z");
        task.scheduleRetry(retryTime, "  MODEL_TIMEOUT  ");

        assertEquals(AiTaskStatus.RETRYING, task.getStatus());
        assertEquals(retryTime, task.getNextRetryAt());
        assertEquals("MODEL_TIMEOUT", task.getLastErrorCode());
    }

    @Test
    void retryingTaskCanEnterAnotherProcessingAttempt() {
        AiTask task = newTask();
        task.markProcessing(Instant.parse("2026-12-04T00:00:00Z"));
        task.scheduleRetry(
                Instant.parse("2026-12-04T00:05:00Z"),
                "MODEL_TIMEOUT");

        Instant secondAttempt = Instant.parse("2026-12-04T00:05:00Z");
        task.markProcessing(secondAttempt);

        assertEquals(AiTaskStatus.PROCESSING, task.getStatus());
        assertEquals(2, task.getAttemptCount());
        assertEquals(secondAttempt, task.getLastAttemptAt());
        assertNull(task.getNextRetryAt());
        assertNull(task.getLastErrorCode());
    }

    @Test
    void completedTaskRequiresProcessingState() {
        AiTask task = newTask();

        assertThrows(
                IllegalStateException.class,
                () -> task.markCompleted(
                        Instant.parse("2026-12-04T00:10:00Z")));
    }

    @Test
    void processingTaskCanBeCompleted() {
        AiTask task = newTask();
        task.markProcessing(Instant.parse("2026-12-04T00:00:00Z"));

        Instant completedAt = Instant.parse("2026-12-04T00:01:00Z");
        task.markCompleted(completedAt);

        assertEquals(AiTaskStatus.COMPLETED, task.getStatus());
        assertEquals(completedAt, task.getCompletedAt());
        assertNull(task.getNextRetryAt());
        assertNull(task.getLastErrorCode());
    }

    @Test
    void retryingTaskCanBeMarkedFailed() {
        AiTask task = newTask();
        task.markProcessing(Instant.parse("2026-12-04T00:00:00Z"));
        task.scheduleRetry(
                Instant.parse("2026-12-04T00:05:00Z"),
                "MODEL_TIMEOUT");

        Instant failedAt = Instant.parse("2026-12-04T00:06:00Z");
        task.markFailed(failedAt, "MAX_ATTEMPTS_EXCEEDED");

        assertEquals(AiTaskStatus.FAILED, task.getStatus());
        assertEquals(failedAt, task.getFailedAt());
        assertEquals("MAX_ATTEMPTS_EXCEEDED", task.getLastErrorCode());
        assertNull(task.getNextRetryAt());
    }

    @Test
    void rejectsErrorCodesLongerThanColumnLimit() {
        AiTask task = newTask();
        task.markProcessing(Instant.parse("2026-12-04T00:00:00Z"));

        assertThrows(
                IllegalArgumentException.class,
                () -> task.scheduleRetry(
                        Instant.parse("2026-12-04T00:05:00Z"),
                        "X".repeat(101)));
    }

    @Test
    void normalizesLowercaseErrorCodesToUppercase() {
        AiTask task = newTask();
        task.markProcessing(Instant.parse("2026-12-04T00:00:00Z"));

        task.scheduleRetry(
                Instant.parse("2026-12-04T00:05:00Z"),
                "  model_timeout  ");

        assertEquals("MODEL_TIMEOUT", task.getLastErrorCode());
        assertEquals(AiTaskStatus.RETRYING, task.getStatus());
    }

    @Test
    void rejectsFreeFormErrorMessagesAsErrorCodes() {
        AiTask task = newTask();
        task.markProcessing(Instant.parse("2026-12-04T00:00:00Z"));

        assertThrows(
                IllegalArgumentException.class,
                () -> task.scheduleRetry(
                        Instant.parse("2026-12-04T00:05:00Z"),
                        "Customer reported failure: private details"));

        assertEquals(AiTaskStatus.PROCESSING, task.getStatus());
        assertNull(task.getNextRetryAt());
        assertNull(task.getLastErrorCode());
    }
    @Test
    void rejectsFreeFormErrorMessagesWhenMarkingFailed() {
        AiTask task = newTask();
        task.markProcessing(Instant.parse("2026-12-04T00:00:00Z"));

        assertThrows(
                IllegalArgumentException.class,
                () -> task.markFailed(
                        Instant.parse("2026-12-04T00:05:00Z"),
                        "Customer reported failure: private details"));

        assertEquals(AiTaskStatus.PROCESSING, task.getStatus());
        assertNull(task.getFailedAt());
        assertNull(task.getLastErrorCode());
    }
    private AiTask newTask() {
        return new AiTask(
                UUID.randomUUID(),
                AiTaskType.REPAIR_ASSESSMENT);
    }
}