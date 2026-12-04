package com.fixforward.ai.dto;

import com.fixforward.ai.domain.enums.AiUsageOperation;

import java.util.UUID;

/**
 * Non-sensitive correlation metadata for one application-level AI invocation.
 *
 * This context must never contain prompts, extracted text, model output,
 * credentials, or raw exception messages.
 */
public record AiUsageContext(
        AiUsageOperation operation,
        UUID correlationId,
        UUID aiTaskId,
        int attemptNumber) {

    public AiUsageContext {
        if (operation == null) {
            throw new IllegalArgumentException(
                    "AI usage operation must not be null.");
        }

        if (correlationId == null) {
            throw new IllegalArgumentException(
                    "AI usage correlation ID must not be null.");
        }

        if (attemptNumber < 1) {
            throw new IllegalArgumentException(
                    "AI usage attempt number must be positive.");
        }
    }
}