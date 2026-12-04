package com.fixforward.ai.domain.entity;

import com.fixforward.ai.domain.enums.AiTaskStatus;
import com.fixforward.ai.domain.enums.AiTaskType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * Tracks one AI operation associated with an external repair request.
 *
 * Repair Request Service owns the repair request itself. This entity
 * stores only its external identifier.
 *
 * A retry updates the same task rather than creating another task.
 */
@Entity
@Table(
        name = "ai_tasks",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_ai_tasks_request_type",
                        columnNames = {"repair_request_id", "task_type"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_ai_tasks_status_retry",
                        columnList = "status,next_retry_at"
                )
        }
)
public class AiTask {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(
            name = "repair_request_id",
            nullable = false,
            updatable = false
    )
    private UUID repairRequestId;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "task_type",
            nullable = false,
            length = 40,
            updatable = false
    )
    private AiTaskType taskType;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "status",
            nullable = false,
            length = 24
    )
    private AiTaskStatus status = AiTaskStatus.PENDING;

    @Column(
            name = "attempt_count",
            nullable = false
    )
    private int attemptCount = 0;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Column(name = "next_retry_at")
    private Instant nextRetryAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "failed_at")
    private Instant failedAt;

    /**
     * Store a stable, sanitised error code only.
     * Do not store raw exception messages or customer-provided text here.
     */
    @Column(name = "last_error_code", length = 100)
    private String lastErrorCode;

    @CreationTimestamp
    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    @UpdateTimestamp
    @Column(
            name = "updated_at",
            nullable = false
    )
    private Instant updatedAt;

    protected AiTask() {
        // Required by JPA.
    }

    public AiTask(UUID repairRequestId, AiTaskType taskType) {
        if (repairRequestId == null) {
            throw new IllegalArgumentException(
                    "Repair request ID must not be null.");
        }

        if (taskType == null) {
            throw new IllegalArgumentException(
                    "AI task type must not be null.");
        }

        this.repairRequestId = repairRequestId;
        this.taskType = taskType;
        this.status = AiTaskStatus.PENDING;
        this.attemptCount = 0;
    }

    /**
     * Records the beginning of an actual processing attempt.
     * Retry eligibility and scheduling policy are handled by the
     * later retry orchestration task.
     */
    public void markProcessing(Instant attemptedAt) {
        if (attemptedAt == null) {
            throw new IllegalArgumentException(
                    "Attempt timestamp must not be null.");
        }

        if (status != AiTaskStatus.PENDING
                && status != AiTaskStatus.RETRYING) {
            throw new IllegalStateException(
                    "Only pending or retrying tasks can enter processing.");
        }

        this.status = AiTaskStatus.PROCESSING;
        this.attemptCount++;
        this.lastAttemptAt = attemptedAt;
        this.nextRetryAt = null;
        this.lastErrorCode = null;
    }

    /**
     * Records a retry scheduled by the retry orchestration layer.
     */
    public void scheduleRetry(Instant retryAt, String errorCode) {
        if (status != AiTaskStatus.PROCESSING) {
            throw new IllegalStateException(
                    "Only processing tasks can be scheduled for retry.");
        }

        if (retryAt == null) {
            throw new IllegalArgumentException(
                    "Retry timestamp must not be null.");
        }

        String normalizedErrorCode = normalizeErrorCode(errorCode);

        this.status = AiTaskStatus.RETRYING;
        this.nextRetryAt = retryAt;
        this.lastErrorCode = normalizedErrorCode;
    }

    /**
     * Marks a successfully validated assessment task as completed.
     */
    public void markCompleted(Instant completedAt) {
        if (status != AiTaskStatus.PROCESSING) {
            throw new IllegalStateException(
                    "Only processing tasks can be completed.");
        }

        if (completedAt == null) {
            throw new IllegalArgumentException(
                    "Completion timestamp must not be null.");
        }

        this.status = AiTaskStatus.COMPLETED;
        this.completedAt = completedAt;
        this.nextRetryAt = null;
        this.failedAt = null;
        this.lastErrorCode = null;
    }

    /**
     * Marks a task as permanently failed after processing/retry exhaustion.
     */
    public void markFailed(Instant failedAt, String errorCode) {
        if (status != AiTaskStatus.PROCESSING
                && status != AiTaskStatus.RETRYING) {
            throw new IllegalStateException(
                    "Only processing or retrying tasks can be failed.");
        }

        if (failedAt == null) {
            throw new IllegalArgumentException(
                    "Failure timestamp must not be null.");
        }

        String normalizedErrorCode = normalizeErrorCode(errorCode);

        this.status = AiTaskStatus.FAILED;
        this.failedAt = failedAt;
        this.nextRetryAt = null;
        this.lastErrorCode = normalizedErrorCode;
    }

    private String normalizeErrorCode(String errorCode) {
        if (errorCode == null || errorCode.isBlank()) {
            return null;
        }

        String normalized = errorCode.trim().toUpperCase(Locale.ROOT);

        if (normalized.length() > 100) {
            throw new IllegalArgumentException(
                    "Error code must not exceed 100 characters.");
        }

        if (!normalized.matches("[A-Z0-9_]+")) {
            throw new IllegalArgumentException(
                    "Error code must contain only letters, digits, and underscores.");
        }

        return normalized;
    }

    public UUID getId() {
        return id;
    }

    public UUID getRepairRequestId() {
        return repairRequestId;
    }

    public AiTaskType getTaskType() {
        return taskType;
    }

    public AiTaskStatus getStatus() {
        return status;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public Instant getLastAttemptAt() {
        return lastAttemptAt;
    }

    public Instant getNextRetryAt() {
        return nextRetryAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getFailedAt() {
        return failedAt;
    }

    public String getLastErrorCode() {
        return lastErrorCode;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}