package com.fixforward.ai.service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
class RepairProgressAssistantServiceTests {
    private JdbcTemplate jdbc;private ChatClient chat;private ChatClient.ChatClientRequestSpec request;
    private ChatClient.CallResponseSpec response;private RepairProgressAssistantService service;private PromptVersionService prompts;
    @BeforeEach void setUp(){
        jdbc=mock(JdbcTemplate.class);chat=mock(ChatClient.class);request=mock(ChatClient.ChatClientRequestSpec.class);
        response=mock(ChatClient.CallResponseSpec.class);prompts=mock(PromptVersionService.class);
        when(prompts.getActive("REPAIR_PROGRESS_ASSISTANT")).thenReturn(
            new PromptVersionService.VersionedPrompt("REPAIR_PROGRESS_ASSISTANT","v1","system"));
        service=new RepairProgressAssistantService(jdbc,chat,prompts);
        when(chat.prompt()).thenReturn(request);when(request.system(anyString())).thenReturn(request);
        when(request.user(anyString())).thenReturn(request);when(request.call()).thenReturn(response);
        when(response.content()).thenReturn("Your repair has moved to technician assignment.");
    }
    @Test void scopesHistoryToCustomerAndExplainsRecordedTransitions(){
        UUID job=UUID.randomUUID(),customer=UUID.randomUUID();
        when(jdbc.query(anyString(),any(org.springframework.jdbc.core.RowMapper.class),eq(job),eq(customer)))
            .thenReturn(List.of(new com.fixforward.ai.dto.RepairProgressEventDto("BOOKING_CONFIRMED","TECHNICIAN_ASSIGNED",
                Instant.parse("2026-12-01T10:00:00Z"))));
        var result=service.answer(job,customer,"What is happening?");
        assertTrue(result.grounded());assertEquals(job,result.repairJobId());assertEquals(1,result.statusHistory().size());
        verify(jdbc).query(contains("customer_id = ?"),any(org.springframework.jdbc.core.RowMapper.class),eq(job),eq(customer));
        verify(chat).prompt();
    }
    @Test void doesNotCallModelWhenCustomerScopedHistoryIsEmpty(){
        UUID job=UUID.randomUUID(),customer=UUID.randomUUID();
        when(jdbc.query(anyString(),any(org.springframework.jdbc.core.RowMapper.class),eq(job),eq(customer))).thenReturn(List.of());
        var result=service.answer(job,customer,"What is happening?");
        assertFalse(result.grounded());assertTrue(result.statusHistory().isEmpty());verifyNoInteractions(chat);
    }
}
