package com.fixforward.ai.repository;

import com.fixforward.ai.domain.entity.Conversation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ConversationRepository
        extends JpaRepository<Conversation, UUID> {

    /**
     * Owner-scoped lookup for customer-facing access.
     */
    Optional<Conversation> findByIdAndOwnerUserId(
            UUID conversationId,
            UUID ownerUserId);

    /**
     * Returns only conversations belonging to the authenticated owner.
     */
    Page<Conversation> findAllByOwnerUserIdOrderByUpdatedAtDesc(
            UUID ownerUserId,
            Pageable pageable);
}