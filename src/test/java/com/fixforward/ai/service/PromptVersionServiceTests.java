package com.fixforward.ai.service;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
class PromptVersionServiceTests {
    @Test void resolvesTheActiveVersionByPromptKey() {
        JdbcTemplate jdbc=mock(JdbcTemplate.class);
        var expected=new PromptVersionService.VersionedPrompt("RAG_TECHNICAL_ASSISTANT","v1","system prompt");
        when(jdbc.query(anyString(),org.mockito.ArgumentMatchers.<ResultSetExtractor<PromptVersionService.VersionedPrompt>>any(),
                eq("RAG_TECHNICAL_ASSISTANT"))).thenReturn(expected);
        var actual=new PromptVersionService(jdbc).getActive("RAG_TECHNICAL_ASSISTANT");
        assertEquals(expected,actual);
        verify(jdbc).query(contains("is_active=TRUE"),
                org.mockito.ArgumentMatchers.<ResultSetExtractor<PromptVersionService.VersionedPrompt>>any(),
                eq("RAG_TECHNICAL_ASSISTANT"));
    }
}
