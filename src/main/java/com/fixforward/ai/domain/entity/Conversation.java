package com.fixforward.ai.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * Stores an AI conversation owned by an external Identity Service user.
 *
 * The owner and optional resource context are external references.
 * This service does not own user, product, repair-request, booking,
 * or other business-service records.
 */
@Entity
@Table(
        name = "conversations",
        indexes = {
                @Index(
                        name = "idx_conversations_owner_updated",
                        columnList = "owner_user_id,updated_at"
                )
        }
)
public class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /**
     * External user identifier supplied by the authenticated identity context.
     * No cross-service foreign key is created.
     */
    @Column(
            name = "owner_user_id",
            nullable = false,
            updatable = false
    )
    private UUID ownerUserId;

    /**
     * Optional external resource type, for example REPAIR_REQUEST or PRODUCT.
     * This is a reference label, not an owned business record.
     */
    @Column(
            name = "context_type",
            length = 80,
            updatable = false
    )
    private String contextType;

    /**
     * Optional external business-resource UUID.
     * Must be supplied together with contextType.
     */
    @Column(
            name = "context_id",
            updatable = false
    )
    private UUID contextId;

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

    protected Conversation() {
        // Required by JPA.
    }

    public Conversation(UUID ownerUserId) {
        this(ownerUserId, null, null);
    }

    public Conversation(
            UUID ownerUserId,
            String contextType,
            UUID contextId) {

        if (ownerUserId == null) {
            throw new IllegalArgumentException(
                    "Conversation owner user ID must not be null.");
        }

        if ((contextType == null) != (contextId == null)) {
            throw new IllegalArgumentException(
                    "Context type and context ID must both be supplied or both be null.");
        }

        this.ownerUserId = ownerUserId;
        this.contextType = normalizeContextType(contextType);
        this.contextId = contextId;
    }

    private String normalizeContextType(String value) {
        if (value == null) {
            return null;
        }

        String normalized = value.trim().toUpperCase(Locale.ROOT);

        if (!normalized.matches("[A-Z][A-Z0-9_]{0,79}")) {
            throw new IllegalArgumentException(
                    "Context type must contain 1 to 80 uppercase letters, digits, or underscores and start with a letter.");
        }

        return normalized;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerUserId() {
        return ownerUserId;
    }

    public String getContextType() {
        return contextType;
    }

    public UUID getContextId() {
        return contextId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}