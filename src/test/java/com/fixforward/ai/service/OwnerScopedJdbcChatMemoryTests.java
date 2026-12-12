package com.fixforward.ai.service;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
class OwnerScopedJdbcChatMemoryTests {
    @Test void rejectsMalformedConversationScope(){var memory=new OwnerScopedJdbcChatMemory(mock(JdbcTemplate.class));assertThrows(IllegalArgumentException.class,()->memory.get("bad-id"));}
    @Test void conversationKeyContainsOwnerAndConversationIds(){
        UUID owner=UUID.randomUUID(),conversation=UUID.randomUUID();
        assertEquals(owner+":"+conversation,OwnerScopedJdbcChatMemory.key(owner,conversation));
    }
    @Test void retrievesOnlyMessagesForTheScopedOwner(){
        JdbcTemplate jdbc=mock(JdbcTemplate.class);var memory=new OwnerScopedJdbcChatMemory(jdbc);
        UUID owner=UUID.randomUUID(),conversation=UUID.randomUUID();
        when(jdbc.query(anyString(),any(RowMapper.class),eq(conversation),eq(owner)))
            .thenReturn(List.of(new org.springframework.ai.chat.messages.UserMessage("hello")));
        var messages=memory.get(OwnerScopedJdbcChatMemory.key(owner,conversation));
        assertEquals(1,messages.size());
        verify(jdbc).query(contains("c.owner_user_id=?"),any(RowMapper.class),eq(conversation),eq(owner));
    }
}
