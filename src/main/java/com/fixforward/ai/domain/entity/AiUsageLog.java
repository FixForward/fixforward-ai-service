package com.fixforward.ai.domain.entity;

import com.fixforward.ai.domain.enums.AiUsageOperation;
import com.fixforward.ai.domain.enums.AiUsageStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * Stores operational metadata for one AI model invocation.
 *
 * Customer content, prompts, model responses, credentials and raw
 * provider exceptions must never be stored in this entity.
 *
 * Missing provider-reported token usage remains null; token estimates
 * are deliberately not invented.
 */
@Entity
@Table(name = "ai_usage_logs")
public class AiUsageLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "ai_task_id")
    private UUID aiTaskId;

    @Column(
            name = "correlation_id",
            nullable = false,
            updatable = false
    )
    private UUID correlationId;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "operation_type",
            nullable = false,
            length = 40,
            updatable = false
    )
    private AiUsageOperation operationType;

    @Column(
            name = "provider",
            nullable = false,
            length = 50,
            updatable = false
    )
    private String provider;

    @Column(
            name = "model",
            nullable = false,
            length = 150,
            updatable = false
    )
    private String model;

    @Column(name = "prompt_tokens")
    private Integer promptTokens;

    @Column(name = "completion_tokens")
    private Integer completionTokens;

    @Column(name = "total_tokens")
    private Integer totalTokens;

    @Column(
            name = "duration_ms",
            nullable = false
    )
    private long durationMs;

    @Column(
            name = "attempt_number",
            nullable = false
    )
    private int attemptNumber;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "status",
            nullable = false,
            length = 16
    )
    private AiUsageStatus status;

    @Column(name = "error_code", length = 100)
    private String errorCode;

    @CreationTimestamp
    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    protected AiUsageLog() {
        // Required by JPA.
    }

    public AiUsageLog(
            UUID aiTaskId,
            UUID correlationId,
            AiUsageOperation operationType,
            String provider,
            String model,
            Integer promptTokens,
            Integer completionTokens,
            Integer totalTokens,
            long durationMs,
            int attemptNumber,
            AiUsageStatus status,
            String errorCode) {

        if (correlationId == null) {
            throw new IllegalArgumentException(
                    "AI usage correlation ID must not be null.");
        }

        if (operationType == null) {
            throw new IllegalArgumentException(
                    "AI usage operation type must not be null.");
        }

        if (provider == null || provider.isBlank()
                || provider.trim().length() > 50) {
            throw new IllegalArgumentException(
                    "Provider must contain 1 to 50 characters.");
        }

        if (model == null || model.isBlank()
                || model.trim().length() > 150) {
            throw new IllegalArgumentException(
                    "Model must contain 1 to 150 characters.");
        }

        validateTokenCount(promptTokens, "Prompt");
        validateTokenCount(completionTokens, "Completion");
        validateTokenCount(totalTokens, "Total");

        if (durationMs < 0) {
            throw new IllegalArgumentException(
                    "AI invocation duration must not be negative.");
        }

        if (attemptNumber < 1) {
            throw new IllegalArgumentException(
                    "AI usage attempt number must be positive.");
        }

        if (status == null) {
            throw new IllegalArgumentException(
                    "AI usage status must not be null.");
        }

        this.errorCode = normalizeErrorCode(status, errorCode);

        this.aiTaskId = aiTaskId;
        this.correlationId = correlationId;
        this.operationType = operationType;
        this.provider = provider.trim();
        this.model = model.trim();
        this.promptTokens = promptTokens;
        this.completionTokens = completionTokens;
        this.totalTokens = totalTokens;
        this.durationMs = durationMs;
        this.attemptNumber = attemptNumber;
        this.status = status;
    }

    private void validateTokenCount(Integer value, String label) {
        if (value != null && value < 0) {
            throw new IllegalArgumentException(
                    label + " token count must not be negative.");
        }
    }

    private String normalizeErrorCode(
            AiUsageStatus status,
            String errorCode) {

        if (status == AiUsageStatus.SUCCESS) {
            if (errorCode != null) {
                throw new IllegalArgumentException(
                        "Successful usage records cannot contain an error code.");
            }

            return null;
        }

        if (errorCode == null || errorCode.isBlank()) {
            throw new IllegalArgumentException(
                    "Failed usage records require a stable error code.");
        }

        String normalized = errorCode.trim().toUpperCase(Locale.ROOT);

        if (normalized.length() > 100
                || !normalized.matches("[A-Z0-9_]+")) {
            throw new IllegalArgumentException(
                    "AI usage error code is invalid.");
        }

        return normalized;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAiTaskId() {
        return aiTaskId;
    }

    public UUID getCorrelationId() {
        return correlationId;
    }

    public AiUsageOperation getOperationType() {
        return operationType;
    }

    public String getProvider() {
        return provider;
    }

    public String getModel() {
        return model;
    }

    public Integer getPromptTokens() {
        return promptTokens;
    }

    public Integer getCompletionTokens() {
        return completionTokens;
    }

    public Integer getTotalTokens() {
        return totalTokens;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public int getAttemptNumber() {
        return attemptNumber;
    }

    public AiUsageStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}