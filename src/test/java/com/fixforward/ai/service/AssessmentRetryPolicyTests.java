package com.fixforward.ai.service;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class AssessmentRetryPolicyTests {

    private static final Instant FAILURE_TIME =
            Instant.parse("2026-12-04T04:00:00Z");

    @Test
    void firstFailureSchedulesInitialDelay() {
        AssessmentRetryPolicy policy = defaultPolicy();

        assertEquals(
                FAILURE_TIME.plusSeconds(30),
                policy.nextRetryAt(FAILURE_TIME, 1));
    }

    @Test
    void secondFailureDoublesRetryDelay() {
        AssessmentRetryPolicy policy = defaultPolicy();

        assertEquals(
                FAILURE_TIME.plusSeconds(60),
                policy.nextRetryAt(FAILURE_TIME, 2));
    }

    @Test
    void retryDelayIsCappedAtMaximum() {
        AssessmentRetryPolicy policy = new AssessmentRetryPolicy(
                10,
                Duration.ofSeconds(30),
                Duration.ofMinutes(2));

        assertEquals(
                FAILURE_TIME.plus(Duration.ofMinutes(2)),
                policy.nextRetryAt(FAILURE_TIME, 5));
    }

    @Test
    void maximumAttemptsIncludeInitialAttempt() {
        AssessmentRetryPolicy policy = defaultPolicy();

        assertTrue(policy.hasAttemptsRemaining(1));
        assertTrue(policy.hasAttemptsRemaining(2));
        assertFalse(policy.hasAttemptsRemaining(3));
        assertEquals(3, policy.getMaxAttempts());

        assertThrows(
                IllegalStateException.class,
                () -> policy.nextRetryAt(FAILURE_TIME, 3));
    }

    @Test
    void rejectsInvalidMaximumAttemptCount() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AssessmentRetryPolicy(
                        0,
                        Duration.ofSeconds(30),
                        Duration.ofMinutes(5)));
    }

    @Test
    void rejectsNonPositiveRetryDelay() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AssessmentRetryPolicy(
                        3,
                        Duration.ZERO,
                        Duration.ofMinutes(5)));
    }

    @Test
    void rejectsMaximumDelayShorterThanInitialDelay() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AssessmentRetryPolicy(
                        3,
                        Duration.ofMinutes(2),
                        Duration.ofMinutes(1)));
    }

    private AssessmentRetryPolicy defaultPolicy() {
        return new AssessmentRetryPolicy(
                3,
                Duration.ofSeconds(30),
                Duration.ofMinutes(5));
    }
}