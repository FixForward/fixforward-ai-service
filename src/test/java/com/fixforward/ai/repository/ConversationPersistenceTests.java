package com.fixforward.ai.repository;

import com.fixforward.ai.domain.entity.Conversation;
import com.fixforward.ai.domain.entity.ConversationMessage;
import com.fixforward.ai.domain.enums.ConversationMessageRole;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Transactional
class ConversationPersistenceTests {

    @Autowired
    private ConversationRepository conversationRepository;

    @Autowired
    private ConversationMessageRepository conversationMessageRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void persistsConversationAndEnforcesOwnerScopedLookup() {
        UUID ownerId = UUID.randomUUID();
        UUID anotherOwnerId = UUID.randomUUID();

        Conversation conversation = conversationRepository.saveAndFlush(
                new Conversation(
                        ownerId,
                        "REPAIR_REQUEST",
                        UUID.randomUUID()));

        assertNotNull(conversation.getId());
        assertNotNull(conversation.getCreatedAt());
        assertNotNull(conversation.getUpdatedAt());

        UUID conversationId = conversation.getId();

        entityManager.clear();

        Conversation retrieved = conversationRepository
                .findByIdAndOwnerUserId(conversationId, ownerId)
                .orElseThrow();

        assertEquals(conversationId, retrieved.getId());
        assertEquals(ownerId, retrieved.getOwnerUserId());
        assertEquals("REPAIR_REQUEST", retrieved.getContextType());

        assertTrue(
                conversationRepository
                        .findByIdAndOwnerUserId(conversationId, anotherOwnerId)
                        .isEmpty());
    }

    @Test
    void listsOnlyConversationsOwnedByRequestedUser() {
        UUID ownerId = UUID.randomUUID();
        UUID anotherOwnerId = UUID.randomUUID();

        conversationRepository.saveAndFlush(
                new Conversation(ownerId));

        conversationRepository.saveAndFlush(
                new Conversation(ownerId));

        conversationRepository.saveAndFlush(
                new Conversation(anotherOwnerId));

        Page<Conversation> page =
                conversationRepository.findAllByOwnerUserIdOrderByUpdatedAtDesc(
                        ownerId,
                        PageRequest.of(0, 10));

        assertEquals(2, page.getTotalElements());
        assertFalse(page.getContent().isEmpty());

        assertTrue(
                page.getContent().stream().allMatch(
                        item -> item.getOwnerUserId().equals(ownerId)));
    }

    @Test
    void persistsMessagesAndRetrievesThemInSequenceOrderForOwner() {
        UUID ownerId = UUID.randomUUID();
        UUID anotherOwnerId = UUID.randomUUID();

        Conversation conversation = conversationRepository.saveAndFlush(
                new Conversation(ownerId));

        UUID conversationId = conversation.getId();

        ConversationMessage second = new ConversationMessage(
                conversation,
                2,
                ConversationMessageRole.ASSISTANT,
                "Please check the drain hose.");

        ConversationMessage first = new ConversationMessage(
                conversation,
                1,
                ConversationMessageRole.USER,
                "The washing machine is not draining.");

        conversationMessageRepository.saveAndFlush(second);
        conversationMessageRepository.saveAndFlush(first);

        entityManager.clear();

        List<ConversationMessage> messages =
                conversationMessageRepository
                        .findAllByConversation_IdAndConversation_OwnerUserIdOrderBySequenceNumberAsc(
                                conversationId,
                                ownerId);

        assertEquals(2, messages.size());
        assertEquals(1L, messages.get(0).getSequenceNumber());
        assertEquals(2L, messages.get(1).getSequenceNumber());

        assertEquals(
                ConversationMessageRole.USER,
                messages.get(0).getRole());

        assertEquals(
                ConversationMessageRole.ASSISTANT,
                messages.get(1).getRole());

        assertTrue(
                conversationMessageRepository
                        .findAllByConversation_IdAndConversation_OwnerUserIdOrderBySequenceNumberAsc(
                                conversationId,
                                anotherOwnerId)
                        .isEmpty());

        assertTrue(
                conversationMessageRepository
                        .findByConversation_IdAndSequenceNumberAndConversation_OwnerUserId(
                                conversationId,
                                1,
                                anotherOwnerId)
                        .isEmpty());
    }

    @Test
    void rejectsDuplicateSequenceNumberWithinConversation() {
        Conversation conversation = conversationRepository.saveAndFlush(
                new Conversation(UUID.randomUUID()));

        conversationMessageRepository.saveAndFlush(
                new ConversationMessage(
                        conversation,
                        1,
                        ConversationMessageRole.USER,
                        "First message."));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> conversationMessageRepository.saveAndFlush(
                        new ConversationMessage(
                                conversation,
                                1,
                                ConversationMessageRole.ASSISTANT,
                                "Duplicate sequence.")));
    }

    @Test
    void allowsSameSequenceNumberInDifferentConversations() {
        Conversation firstConversation =
                conversationRepository.saveAndFlush(
                        new Conversation(UUID.randomUUID()));

        Conversation secondConversation =
                conversationRepository.saveAndFlush(
                        new Conversation(UUID.randomUUID()));

        conversationMessageRepository.saveAndFlush(
                new ConversationMessage(
                        firstConversation,
                        1,
                        ConversationMessageRole.USER,
                        "First conversation message."));

        conversationMessageRepository.saveAndFlush(
                new ConversationMessage(
                        secondConversation,
                        1,
                        ConversationMessageRole.USER,
                        "Second conversation message."));

        assertEquals(
                2L,
                conversationMessageRepository.count());
    }

    @Test
    void deletingConversationCascadesToItsMessages() {
        Conversation conversation = conversationRepository.saveAndFlush(
                new Conversation(UUID.randomUUID()));

        UUID conversationId = conversation.getId();

        conversationMessageRepository.saveAndFlush(
                new ConversationMessage(
                        conversation,
                        1,
                        ConversationMessageRole.USER,
                        "Message to be deleted."));

        assertEquals(
                1L,
                conversationMessageRepository.countByConversation_Id(
                        conversationId));

        // Execute a database-level delete to verify the FK ON DELETE CASCADE.
        // Clear the persistence context so Hibernate does not process managed
        // child references while PostgreSQL performs the cascade.
        entityManager.clear();

        int deletedConversationCount = entityManager.createNativeQuery(
                "DELETE FROM conversations WHERE id = :conversationId")
                .setParameter("conversationId", conversationId)
                .executeUpdate();

        assertEquals(1, deletedConversationCount);

        entityManager.clear();

        assertEquals(
                0L,
                conversationMessageRepository.countByConversation_Id(
                        conversationId));
    }
}