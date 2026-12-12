package com.fixforward.ai.service;

import com.fixforward.ai.dto.KnowledgeDocumentRequest;
import com.fixforward.ai.dto.KnowledgeSearchRequest;
import com.fixforward.ai.dto.KnowledgeSourceType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest
/** Exercises indexing, pgvector similarity retrieval and cited response with deterministic provider stubs. */
class RagPgVectorEndToEndTests {

    @Autowired private KnowledgeDocumentIndexingService indexingService;
    @Autowired private RagAssistantService ragAssistantService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @MockitoBean private EmbeddingModel embeddingModel;
    @MockitoBean private ChatClient chatClient;

    private ChatClient.ChatClientRequestSpec requestSpec;
    private ChatClient.CallResponseSpec responseSpec;
    private UUID documentId;
    private float[] vector;

    @BeforeEach
    void setUp() {
        documentId = UUID.randomUUID();
        vector = new float[1536];
        java.util.Arrays.fill(vector, 0.025f);
        when(embeddingModel.embed(anyString())).thenReturn(vector);
        // The indexing service uses the batch API; explicitly stub that overload
        // because MockitoBean does not execute the interface's default batch implementation.
        when(embeddingModel.embed(anyList())).thenAnswer(invocation -> {
            java.util.List<String> texts = invocation.getArgument(0);
            return texts.stream().map(ignored -> vector.clone()).toList();
        });
        when(embeddingModel.call(any(EmbeddingRequest.class))).thenAnswer(invocation -> {
            EmbeddingRequest request = invocation.getArgument(0);
            java.util.List<Embedding> embeddings = java.util.stream.IntStream
                    .range(0, request.getInstructions().size())
                    .mapToObj(index -> new Embedding(vector, index))
                    .toList();
            return new EmbeddingResponse(embeddings);
        });

        requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        responseSpec = mock(ChatClient.CallResponseSpec.class);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.content()).thenReturn(
                "Disconnect the appliance from power before inspecting its supply cable. [Electrical safety manual]");
    }

    @AfterEach
    void cleanUp() {
        if (documentId != null) {
            jdbcTemplate.update("DELETE FROM vector_store WHERE metadata ->> 'documentId' = ?", documentId.toString());
            jdbcTemplate.update("DELETE FROM ai_knowledge_documents WHERE document_id = ?", documentId);
        }
    }

    @Test
    void indexesIntoRealPgVectorRetrievesAndProducesCitedAnswer() {
        var indexed = indexingService.index(new KnowledgeDocumentRequest(
                documentId,
                "Electrical safety manual",
                KnowledgeSourceType.SAFETY_BULLETIN,
                "safety/manual-001",
                "Disconnect the appliance from power before inspecting the supply cable. "
                        + "Never handle damaged electrical insulation while the appliance is connected."));

        assertEquals(1, indexed.indexedChunks());

        var answer = ragAssistantService.answer(
                new KnowledgeSearchRequest("What should I do before inspecting a damaged cable?", 3));

        assertTrue(answer.grounded());
        assertEquals(1, answer.sources().size());
        assertEquals(documentId, answer.sources().getFirst().documentId());
        assertTrue(answer.answer().contains("[Electrical safety manual]"));
    }
}
