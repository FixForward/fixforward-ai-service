package com.fixforward.ai.domain.enums;

/**
 * Lifecycle states for an AI processing task.
 */
public enum AiTaskStatus {
    PENDING,
    PROCESSING,
    RETRYING,
    COMPLETED,
    FAILED
}