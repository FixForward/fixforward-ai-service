package com.fixforward.ai.domain.entity;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ConversationEntityTests {

    @Test
    void createsConversationWithoutResourceContext() {
        UUID ownerId = UUID.randomUUID();

        Conversation conversation = new Conversation(ownerId);

        assertEquals(ownerId, conversation.getOwnerUserId());
        assertNull(conversation.getContextType());
        assertNull(conversation.getContextId());
    }

    @Test
    void createsConversationWithNormalizedResourceContext() {
        UUID ownerId = UUID.randomUUID();
        UUID resourceId = UUID.randomUUID();

        Conversation conversation = new Conversation(
                ownerId,
                "  repair_request  ",
                resourceId);

        assertEquals(ownerId, conversation.getOwnerUserId());
        assertEquals("REPAIR_REQUEST", conversation.getContextType());
        assertEquals(resourceId, conversation.getContextId());
    }

    @Test
    void rejectsNullOwner() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new Conversation(null));
    }

    @Test
    void rejectsContextTypeWithoutContextId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new Conversation(
                        UUID.randomUUID(),
                        "PRODUCT",
                        null));
    }

    @Test
    void rejectsContextIdWithoutContextType() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new Conversation(
                        UUID.randomUUID(),
                        null,
                        UUID.randomUUID()));
    }

    @Test
    void rejectsInvalidContextTypeCharacters() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new Conversation(
                        UUID.randomUUID(),
                        "REPAIR-REQUEST",
                        UUID.randomUUID()));
    }

    @Test
    void rejectsContextTypeLongerThanColumnLimit() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new Conversation(
                        UUID.randomUUID(),
                        "A".repeat(81),
                        UUID.randomUUID()));
    }
}