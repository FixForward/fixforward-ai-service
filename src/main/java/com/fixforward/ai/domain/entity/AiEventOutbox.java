package com.fixforward.ai.domain.entity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fixforward.ai.domain.enums.AiEventOutboxStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * Stores a terminal AI assessment event until RabbitMQ confirms publication.
 *
 * The complete versioned event envelope is stored as JSONB. The indexed
 * metadata columns support dispatch, filtering, correlation and monitoring.
 *
 * At-least-once delivery is intentional: a confirmed message can be
 * republished if the publisher crashes before marking this row published.
 * Consumers must deduplicate using eventId.
 */
@Entity
@Table(name = "ai_event_outbox")
public class AiEventOutbox {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(
            name = "event_id",
            nullable = false,
            unique = true,
            updatable = false
    )
    private UUID eventId;

    @Column(
            name = "event_name",
            nullable = false,
            length = 100,
            updatable = false
    )
    private String eventName;

    @Column(
            name = "routing_key",
            nullable = false,
            length = 180,
            updatable = false
    )
    private String routingKey;

    @Column(
            name = "schema_version",
            nullable = false,
            updatable = false
    )
    private int schemaVersion;

    @Column(
            name = "producer",
            nullable = false,
            length = 100,
            updatable = false
    )
    private String producer;

    @Column(
            name = "correlation_id",
            nullable = false,
            updatable = false
    )
    private UUID correlationId;

    @Column(
            name = "occurred_at",
            nullable = false,
            updatable = false
    )
    private Instant occurredAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(
            name = "event_payload",
            nullable = false,
            columnDefinition = "jsonb",
            updatable = false
    )
    private JsonNode eventPayload;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "status",
            nullable = false,
            length = 20
    )
    private AiEventOutboxStatus status = AiEventOutboxStatus.PENDING;

    @Column(
            name = "publish_attempts",
            nullable = false
    )
    private int publishAttempts;

    @Column(
            name = "next_attempt_at",
            nullable = false
    )
    private Instant nextAttemptAt;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "lease_token")
    private UUID leaseToken;

    @Column(name = "published_at")
    private Instant publishedAt;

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

    protected AiEventOutbox() {
        // Required by JPA.
    }

    public AiEventOutbox(
            UUID eventId,
            String eventName,
            String routingKey,
            int schemaVersion,
            String producer,
            UUID correlationId,
            Instant occurredAt,
            JsonNode eventPayload,
            Instant nextAttemptAt) {

        if (eventId == null) {
            throw new IllegalArgumentException("Event ID must not be null.");
        }

        if (eventName == null || eventName.isBlank()
                || eventName.trim().length() > 100) {
            throw new IllegalArgumentException("Event name must contain 1 to 100 characters.");
        }

        if (routingKey == null || routingKey.isBlank()
                || routingKey.trim().length() > 180) {
            throw new IllegalArgumentException("Routing key must contain 1 to 180 characters.");
        }

        if (schemaVersion < 1) {
            throw new IllegalArgumentException("Event schema version must be positive.");
        }

        if (producer == null || producer.isBlank()
                || producer.trim().length() > 100) {
            throw new IllegalArgumentException("Producer must contain 1 to 100 characters.");
        }

        if (correlationId == null) {
            throw new IllegalArgumentException("Correlation ID must not be null.");
        }

        if (occurredAt == null) {
            throw new IllegalArgumentException("Event occurrence timestamp must not be null.");
        }

        if (eventPayload == null || !eventPayload.isObject()) {
            throw new IllegalArgumentException("Event payload must be a JSON object.");
        }

        if (nextAttemptAt == null) {
            throw new IllegalArgumentException("Next attempt timestamp must not be null.");
        }

        this.eventId = eventId;
        this.eventName = eventName.trim();
        this.routingKey = routingKey.trim();
        this.schemaVersion = schemaVersion;
        this.producer = producer.trim();
        this.correlationId = correlationId;
        this.occurredAt = occurredAt;
        this.eventPayload = eventPayload.deepCopy();
        this.status = AiEventOutboxStatus.PENDING;
        this.publishAttempts = 0;
        this.nextAttemptAt = nextAttemptAt;
    }

    /**
     * Claims a due event for publication using a time-limited lease.
     *
     * An expired PUBLISHING lease may be reclaimed after a dispatcher crash.
     */
    public void markPublishing(Instant now, Instant leaseUntil) {
        if (now == null || leaseUntil == null || !leaseUntil.isAfter(now)) {
            throw new IllegalArgumentException("A valid publication lease is required.");
        }

        if (status == AiEventOutboxStatus.PENDING) {
            if (nextAttemptAt.isAfter(now)) {
                throw new IllegalStateException("Outbox event is not due for publication.");
            }
        } else if (status == AiEventOutboxStatus.PUBLISHING) {
            if (lockedUntil == null || lockedUntil.isAfter(now)) {
                throw new IllegalStateException("Outbox event is already leased.");
            }
        } else {
            throw new IllegalStateException("Published outbox events cannot be claimed.");
        }

        this.status = AiEventOutboxStatus.PUBLISHING;
        this.lockedUntil = leaseUntil;
        this.leaseToken = UUID.randomUUID();
        this.publishAttempts++;
    }

    /**
     * Records a successful broker confirmation.
     */
    public void markPublished(UUID expectedLeaseToken, Instant publishedAt) {
        if (status != AiEventOutboxStatus.PUBLISHING) {
            throw new IllegalStateException("Only a claimed outbox event can be published.");
        }

        if (expectedLeaseToken == null
                || !expectedLeaseToken.equals(this.leaseToken)) {
            throw new IllegalStateException("Outbox publication lease is no longer owned by this publisher.");
        }

        if (publishedAt == null) {
            throw new IllegalArgumentException("Publication timestamp must not be null.");
        }

        this.status = AiEventOutboxStatus.PUBLISHED;
        this.publishedAt = publishedAt;
        this.lockedUntil = null;
        this.leaseToken = null;
        this.lastErrorCode = null;
    }

    /**
     * Returns a failed publication to PENDING with a future retry time.
     * Publication retries are not discarded after a fixed attempt count.
     */
    public void schedulePublicationRetry(
            UUID expectedLeaseToken,
            Instant nextAttemptAt,
            String errorCode) {

        if (status != AiEventOutboxStatus.PUBLISHING) {
            throw new IllegalStateException("Only a claimed event can be rescheduled.");
        }

        if (expectedLeaseToken == null
                || !expectedLeaseToken.equals(this.leaseToken)) {
            throw new IllegalStateException("Outbox publication lease is no longer owned by this publisher.");
        }

        if (nextAttemptAt == null) {
            throw new IllegalArgumentException("Next publication attempt must not be null.");
        }

        // Validate all supplied values before mutating the entity.
        String normalizedErrorCode = normalizeErrorCode(errorCode);

        this.status = AiEventOutboxStatus.PENDING;
        this.nextAttemptAt = nextAttemptAt;
        this.lockedUntil = null;
        this.leaseToken = null;
        this.lastErrorCode = normalizedErrorCode;
    }

    private String normalizeErrorCode(String errorCode) {
        if (errorCode == null || errorCode.isBlank()) {
            return "PUBLISH_FAILED";
        }

        String normalized = errorCode.trim().toUpperCase(Locale.ROOT);

        if (normalized.length() > 100
                || !normalized.matches("[A-Z0-9_]+")) {
            throw new IllegalArgumentException("Outbox error code is invalid.");
        }

        return normalized;
    }

    public UUID getId() {
        return id;
    }

    public UUID getEventId() {
        return eventId;
    }

    public String getEventName() {
        return eventName;
    }

    public String getRoutingKey() {
        return routingKey;
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public String getProducer() {
        return producer;
    }

    public UUID getCorrelationId() {
        return correlationId;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public JsonNode getEventPayload() {
        return eventPayload == null ? null : eventPayload.deepCopy();
    }

    public AiEventOutboxStatus getStatus() {
        return status;
    }

    public int getPublishAttempts() {
        return publishAttempts;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public UUID getLeaseToken() {
        return leaseToken;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public Instant getPublishedAt() {
        return publishedAt;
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