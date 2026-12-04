package com.fixforward.ai.domain.enums;

/**
 * Publication lifecycle for a transactional outbox event.
 *
 * PUBLISHING records are protected by a time-limited lease.
 * An expired lease allows another dispatcher to retry publication.
 */
public enum AiEventOutboxStatus {
    PENDING,
    PUBLISHING,
    PUBLISHED
}