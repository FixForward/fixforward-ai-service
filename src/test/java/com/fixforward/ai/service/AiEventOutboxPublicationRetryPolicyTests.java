package com.fixforward.ai.service;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class AiEventOutboxPublicationRetryPolicyTests {

    private static final Instant NOW =
            Instant.parse("2026-12-04T12:00:00Z");

    private final AiEventOutboxPublicationRetryPolicy policy =
            new AiEventOutboxPublicationRetryPolicy(
                    Duration.ofSeconds(10),
                    Duration.ofMinutes(5));

    @Test
    void firstPublicationFailureUsesInitialDelay() {
        assertEquals(
                NOW.plusSeconds(10),
                policy.nextAttemptAt(NOW, 1));
    }

    @Test
    void retryDelayDoublesForEachSubsequentAttempt() {
        assertEquals(
                NOW.plusSeconds(20),
                policy.nextAttemptAt(NOW, 2));

        assertEquals(
                NOW.plusSeconds(40),
                policy.nextAttemptAt(NOW, 3));

        assertEquals(
                NOW.plusSeconds(80),
                policy.nextAttemptAt(NOW, 4));
    }

    @Test
    void retryDelayNeverExceedsConfiguredMaximum() {
        assertEquals(
                NOW.plus(Duration.ofMinutes(5)),
                policy.nextAttemptAt(NOW, 6));

        assertEquals(
                NOW.plus(Duration.ofMinutes(5)),
                policy.nextAttemptAt(NOW, 1000));
    }

    @Test
    void rejectsNullCurrentTimestamp() {
        assertThrows(
                IllegalArgumentException.class,
                () -> policy.nextAttemptAt(null, 1));
    }

    @Test
    void rejectsNonPositiveAttemptNumber() {
        assertThrows(
                IllegalArgumentException.class,
                () -> policy.nextAttemptAt(NOW, 0));
    }

    @Test
    void rejectsNonPositiveInitialDelay() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AiEventOutboxPublicationRetryPolicy(
                        Duration.ZERO,
                        Duration.ofMinutes(5)));
    }

    @Test
    void rejectsMaximumDelaySmallerThanInitialDelay() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AiEventOutboxPublicationRetryPolicy(
                        Duration.ofMinutes(2),
                        Duration.ofMinutes(1)));
    }
}