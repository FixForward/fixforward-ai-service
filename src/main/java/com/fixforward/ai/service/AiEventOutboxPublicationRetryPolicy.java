package com.fixforward.ai.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Calculates capped exponential backoff for outbox publication failures.
 *
 * Publication retries are intentionally not limited by an attempt count.
 * The outbox record remains pending until a broker confirmation succeeds.
 */
@Component
public class AiEventOutboxPublicationRetryPolicy {

    private final Duration initialDelay;
    private final Duration maxDelay;

    public AiEventOutboxPublicationRetryPolicy(
            @Value("${fixforward.ai.outbox.publisher.initial-retry-delay:10s}")
            Duration initialDelay,
            @Value("${fixforward.ai.outbox.publisher.max-retry-delay:5m}")
            Duration maxDelay) {

        if (initialDelay == null
                || initialDelay.isZero()
                || initialDelay.isNegative()) {
            throw new IllegalArgumentException(
                    "Initial outbox publication retry delay must be positive.");
        }

        if (maxDelay == null
                || maxDelay.isZero()
                || maxDelay.isNegative()) {
            throw new IllegalArgumentException(
                    "Maximum outbox publication retry delay must be positive.");
        }

        if (maxDelay.compareTo(initialDelay) < 0) {
            throw new IllegalArgumentException(
                    "Maximum retry delay must not be less than the initial delay.");
        }

        this.initialDelay = initialDelay;
        this.maxDelay = maxDelay;
    }

    /**
     * Returns the next retry timestamp using exponential backoff.
     *
     * Attempt 1 uses the initial delay. Each subsequent attempt doubles
     * the delay until the configured maximum is reached.
     */
    public Instant nextAttemptAt(Instant now, int publishAttempt) {
        if (now == null) {
            throw new IllegalArgumentException("Current timestamp must not be null.");
        }

        if (publishAttempt < 1) {
            throw new IllegalArgumentException(
                    "Publication attempt number must be positive.");
        }

        Duration delay = initialDelay;

        for (int attempt = 1;
                attempt < publishAttempt && delay.compareTo(maxDelay) < 0;
                attempt++) {

            try {
                delay = delay.multipliedBy(2);
            } catch (ArithmeticException exception) {
                delay = maxDelay;
            }

            if (delay.compareTo(maxDelay) > 0) {
                delay = maxDelay;
            }
        }

        return now.plus(delay);
    }
}