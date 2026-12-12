package com.fixforward.ai.service;

import com.fixforward.ai.domain.entity.Conversation;
import com.fixforward.ai.repository.ConversationRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class OwnerScopedJdbcChatMemoryIntegrationTests {

    @Autowired private ConversationRepository conversations;
    @Autowired private OwnerScopedJdbcChatMemory memory;
    @Autowired private JdbcTemplate jdbcTemplate;

    private UUID firstConversation;
    private UUID secondConversation;

    @AfterEach
    void cleanUp() {
        if (firstConversation != null) conversations.deleteById(firstConversation);
        if (secondConversation != null) conversations.deleteById(secondConversation);
    }

    @Test
    void persistsAndRetrievesMemoryWithoutCrossCustomerLeakage() {
        UUID firstOwner = UUID.randomUUID();
        UUID secondOwner = UUID.randomUUID();
        firstConversation = conversations.save(new Conversation(firstOwner)).getId();
        secondConversation = conversations.save(new Conversation(secondOwner)).getId();

        memory.add(OwnerScopedJdbcChatMemory.key(firstOwner, firstConversation),
                List.of(new UserMessage("My appliance is a washer."),
                        new AssistantMessage("I will remember that in this conversation.")));
        memory.add(OwnerScopedJdbcChatMemory.key(secondOwner, secondConversation),
                List.of(new UserMessage("My appliance is a refrigerator.")));

        var firstHistory = memory.get(OwnerScopedJdbcChatMemory.key(firstOwner, firstConversation));
        var secondHistory = memory.get(OwnerScopedJdbcChatMemory.key(secondOwner, secondConversation));

        assertEquals(2, firstHistory.size());
        assertEquals("My appliance is a washer.", firstHistory.getFirst().getText());
        assertEquals(1, secondHistory.size());
        assertEquals("My appliance is a refrigerator.", secondHistory.getFirst().getText());

        assertThrows(IllegalArgumentException.class,
                () -> memory.add(OwnerScopedJdbcChatMemory.key(firstOwner, secondConversation),
                        List.of(new UserMessage("Attempt cross-customer write."))));

        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM conversation_messages WHERE conversation_id = ? AND content = ?",
                Integer.class, secondConversation, "Attempt cross-customer write."));
    }
}
