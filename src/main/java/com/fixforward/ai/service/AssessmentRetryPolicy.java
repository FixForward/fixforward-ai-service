package com.fixforward.ai.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Defines the bounded retry policy for AI repair assessment attempts.
 *
 * The configured maximum includes the initial attempt.
 */
@Component
public class AssessmentRetryPolicy {

    private final int maxAttempts;
    private final Duration initialDelay;
    private final Duration maxDelay;

    public AssessmentRetryPolicy(
            @Value("${fixforward.ai.assessment.retry.max-attempts:3}")
            int maxAttempts,
            @Value("${fixforward.ai.assessment.retry.initial-delay:30s}")
            Duration initialDelay,
            @Value("${fixforward.ai.assessment.retry.max-delay:5m}")
            Duration maxDelay) {

        if (maxAttempts < 1) {
            throw new IllegalArgumentException(
                    "Maximum AI assessment attempts must be at least one.");
        }

        if (initialDelay == null || initialDelay.isZero() || initialDelay.isNegative()) {
            throw new IllegalArgumentException(
                    "Initial retry delay must be positive.");
        }

        if (maxDelay == null || maxDelay.isZero() || maxDelay.isNegative()) {
            throw new IllegalArgumentException(
                    "Maximum retry delay must be positive.");
        }

        if (maxDelay.compareTo(initialDelay) < 0) {
            throw new IllegalArgumentException(
                    "Maximum retry delay must not be less than the initial retry delay.");
        }

        this.maxAttempts = maxAttempts;
        this.initialDelay = initialDelay;
        this.maxDelay = maxDelay;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    /**
     * Returns whether another attempt is allowed after the supplied
     * number of completed attempts.
     */
    public boolean hasAttemptsRemaining(int completedAttempts) {
        if (completedAttempts < 1) {
            throw new IllegalArgumentException(
                    "Completed attempt count must be at least one.");
        }

        return completedAttempts < maxAttempts;
    }

    /**
     * Calculates exponential backoff based on the failed attempt number.
     *
     * Attempt 1 uses the initial delay.
     * Attempt 2 doubles the delay.
     * Subsequent attempts continue doubling up to maxDelay.
     */
    public Instant nextRetryAt(Instant failureTime, int failedAttemptNumber) {
        if (failureTime == null) {
            throw new IllegalArgumentException(
                    "Failure timestamp must not be null.");
        }

        if (!hasAttemptsRemaining(failedAttemptNumber)) {
            throw new IllegalStateException(
                    "No retry is allowed after the configured maximum attempts.");
        }

        Duration delay = initialDelay;

        for (int attempt = 1; attempt < failedAttemptNumber; attempt++) {
            if (delay.compareTo(maxDelay) >= 0) {
                break;
            }

            try {
                delay = delay.multipliedBy(2);
            } catch (ArithmeticException exception) {
                delay = maxDelay;
                break;
            }

            if (delay.compareTo(maxDelay) > 0) {
                delay = maxDelay;
            }
        }

        return failureTime.plus(delay);
    }
}