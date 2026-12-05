package com.fixforward.ai.domain.entity;

import com.fixforward.ai.domain.enums.ConversationMessageRole;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ConversationMessageEntityTests {

    @Test
    void createsUserMessage() {
        Conversation conversation = new Conversation(UUID.randomUUID());

        ConversationMessage message = new ConversationMessage(
                conversation,
                1,
                ConversationMessageRole.USER,
                "My washing machine is not draining.");

        assertEquals(conversation, message.getConversation());
        assertEquals(1, message.getSequenceNumber());
        assertEquals(ConversationMessageRole.USER, message.getRole());
        assertEquals(
                "My washing machine is not draining.",
                message.getContent());
    }

    @Test
    void supportsEveryDeclaredMessageRole() {
        Conversation conversation = new Conversation(UUID.randomUUID());

        for (ConversationMessageRole role : ConversationMessageRole.values()) {
            ConversationMessage message = new ConversationMessage(
                    conversation,
                    role.ordinal() + 1,
                    role,
                    "Valid message content.");

            assertEquals(role, message.getRole());
        }
    }

    @Test
    void rejectsNullConversation() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ConversationMessage(
                        null,
                        1,
                        ConversationMessageRole.USER,
                        "Message"));
    }

    @Test
    void rejectsZeroSequenceNumber() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ConversationMessage(
                        new Conversation(UUID.randomUUID()),
                        0,
                        ConversationMessageRole.USER,
                        "Message"));
    }

    @Test
    void rejectsNegativeSequenceNumber() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ConversationMessage(
                        new Conversation(UUID.randomUUID()),
                        -1,
                        ConversationMessageRole.USER,
                        "Message"));
    }

    @Test
    void rejectsNullRole() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ConversationMessage(
                        new Conversation(UUID.randomUUID()),
                        1,
                        null,
                        "Message"));
    }

    @Test
    void rejectsNullContent() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ConversationMessage(
                        new Conversation(UUID.randomUUID()),
                        1,
                        ConversationMessageRole.USER,
                        null));
    }

    @Test
    void rejectsBlankContent() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ConversationMessage(
                        new Conversation(UUID.randomUUID()),
                        1,
                        ConversationMessageRole.USER,
                        "   "));
    }
}