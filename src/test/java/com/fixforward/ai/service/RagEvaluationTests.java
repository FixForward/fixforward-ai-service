package com.fixforward.ai.service;
import com.fixforward.ai.dto.KnowledgeSearchRequest;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
/** Deterministic RAG acceptance evaluation; no live model or paid embedding calls. */
class RagEvaluationTests {
    @Test void groundedEvaluationRequiresRetrievedCitation() {
        VectorStore store=mock(VectorStore.class);ChatClient chat=mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec request=mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec response=mock(ChatClient.CallResponseSpec.class);
        PromptVersionService prompts=mock(PromptVersionService.class);
        when(prompts.getActive("RAG_TECHNICAL_ASSISTANT")).thenReturn(
            new PromptVersionService.VersionedPrompt("RAG_TECHNICAL_ASSISTANT","v1","system"));
        UUID doc=UUID.randomUUID();
        when(store.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(new Document(
            UUID.randomUUID().toString(),"Disconnect power before inspection.",
            Map.of("documentId",doc.toString(),"title","Electrical safety","sourceType","SAFETY_BULLETIN",
                "sourceReference","safety/01","visibility","PUBLIC_TECHNICAL"))));
        when(chat.prompt()).thenReturn(request);when(request.system(anyString())).thenReturn(request);
        when(request.user(anyString())).thenReturn(request);when(request.call()).thenReturn(response);
        when(response.content()).thenReturn("Disconnect power first. [Electrical safety]");
        var answer=new RagAssistantService(store,chat,prompts).answer(new KnowledgeSearchRequest("How to inspect?",3));
        assertTrue(answer.grounded());assertEquals(1,answer.sources().size());
        assertTrue(answer.answer().contains("[Electrical safety]"));
    }
    @Test void evaluationRejectsUncitedModelOutput() {
        VectorStore store=mock(VectorStore.class);ChatClient chat=mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec request=mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec response=mock(ChatClient.CallResponseSpec.class);
        PromptVersionService prompts=mock(PromptVersionService.class);
        when(prompts.getActive("RAG_TECHNICAL_ASSISTANT")).thenReturn(
            new PromptVersionService.VersionedPrompt("RAG_TECHNICAL_ASSISTANT","v1","system"));
        when(store.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(new Document(
            UUID.randomUUID().toString(),"Do not use damaged cables.",
            Map.of("documentId",UUID.randomUUID().toString(),"title","Safety","sourceType","SAFETY_BULLETIN",
                "sourceReference","safety/02","visibility","PUBLIC_TECHNICAL"))));
        when(chat.prompt()).thenReturn(request);when(request.system(anyString())).thenReturn(request);
        when(request.user(anyString())).thenReturn(request);when(request.call()).thenReturn(response);
        when(response.content()).thenReturn("Inspect the cable.");
        var answer=new RagAssistantService(store,chat,prompts).answer(new KnowledgeSearchRequest("Cable safety?",2));
        assertFalse(answer.grounded());
    }
    @Test void evaluationRefusesWhenOnlyPrivateEvidenceIsReturned() {
        VectorStore store=mock(VectorStore.class);ChatClient chat=mock(ChatClient.class);
        PromptVersionService prompts=mock(PromptVersionService.class);
        when(store.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(new Document(
            UUID.randomUUID().toString(),"Private customer record.",
            Map.of("documentId",UUID.randomUUID().toString(),"title","Private","visibility","CUSTOMER_PRIVATE"))));
        var answer=new RagAssistantService(store,chat,prompts).answer(new KnowledgeSearchRequest("Customer history?",2));
        assertFalse(answer.grounded());verifyNoInteractions(chat);
    }
}
