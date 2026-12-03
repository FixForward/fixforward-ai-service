package com.fixforward.ai.repository;

import com.fixforward.ai.domain.entity.ConversationMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConversationMessageRepository
        extends JpaRepository<ConversationMessage, UUID> {
    long countByConversation_Id(UUID conversationId);

    /**
     * Retrieves messages in sequence order, while verifying conversation
     * ownership through the associated conversation.
     */
    List<ConversationMessage>
    findAllByConversation_IdAndConversation_OwnerUserIdOrderBySequenceNumberAsc(
            UUID conversationId,
            UUID ownerUserId);

    /**
     * Retrieves one message only when its conversation belongs to the owner.
     */
    Optional<ConversationMessage>
    findByConversation_IdAndSequenceNumberAndConversation_OwnerUserId(
            UUID conversationId,
            long sequenceNumber,
            UUID ownerUserId);
}