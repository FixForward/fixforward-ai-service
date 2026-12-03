package com.fixforward.ai.domain.entity;

import com.fixforward.ai.domain.enums.ConversationMessageRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Stores one message in an AI conversation.
 *
 * Sequence numbers preserve deterministic message ordering within a
 * conversation. Allocation and concurrency control belong to the
 * later conversation-writing workflow.
 */
@Entity
@Table(
        name = "conversation_messages",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_conversation_messages_sequence",
                        columnNames = {"conversation_id", "sequence_number"}
                )
        }
)
public class ConversationMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "conversation_id",
            nullable = false,
            foreignKey = @ForeignKey(
                    name = "fk_conversation_messages_conversation"
            )
    )
    private Conversation conversation;

    @Column(
            name = "sequence_number",
            nullable = false,
            updatable = false
    )
    private long sequenceNumber;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "role",
            nullable = false,
            length = 16,
            updatable = false
    )
    private ConversationMessageRole role;

    /**
     * Message content is persisted as text.
     * Callers must not log customer message content unnecessarily.
     */
    @Column(
            name = "content",
            nullable = false,
            columnDefinition = "text",
            updatable = false
    )
    private String content;

    @CreationTimestamp
    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    protected ConversationMessage() {
        // Required by JPA.
    }

    public ConversationMessage(
            Conversation conversation,
            long sequenceNumber,
            ConversationMessageRole role,
            String content) {

        if (conversation == null) {
            throw new IllegalArgumentException(
                    "Conversation must not be null.");
        }

        if (sequenceNumber < 1) {
            throw new IllegalArgumentException(
                    "Message sequence number must be positive.");
        }

        if (role == null) {
            throw new IllegalArgumentException(
                    "Message role must not be null.");
        }

        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException(
                    "Message content must not be null or blank.");
        }

        this.conversation = conversation;
        this.sequenceNumber = sequenceNumber;
        this.role = role;
        this.content = content;
    }

    public UUID getId() {
        return id;
    }

    public Conversation getConversation() {
        return conversation;
    }

    public long getSequenceNumber() {
        return sequenceNumber;
    }

    public ConversationMessageRole getRole() {
        return role;
    }

    public String getContent() {
        return content;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}