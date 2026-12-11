package com.fixforward.ai.service;

import com.fixforward.ai.dto.KnowledgeDocumentRequest;
import com.fixforward.ai.dto.KnowledgeSourceType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.EmbeddedDocument;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class KnowledgeDocumentIndexingServiceTests {

    private VectorStore vectorStore;
    private EmbeddingModel embeddingModel;
    private JdbcTemplate jdbcTemplate;
    private KnowledgeDocumentIndexingService service;

    @BeforeEach
    void setUp() {
        vectorStore = mock(VectorStore.class);
        embeddingModel = mock(EmbeddingModel.class);
        jdbcTemplate = mock(JdbcTemplate.class);
        service = new KnowledgeDocumentIndexingService(vectorStore, embeddingModel, jdbcTemplate);
        when(jdbcTemplate.queryForList(anyString(), eq(Integer.class), any()))
                .thenReturn(List.of(0));
        when(embeddingModel.embed(anyList())).thenAnswer(invocation -> {
            List<String> chunks = invocation.getArgument(0);
            return chunks.stream().map(ignored -> new float[1536]).toList();
        });
    }

    @Test
    void indexesTechnicalContentUsingStableChunkIdsAndEmbeddings() {
        UUID id = UUID.randomUUID();
        KnowledgeDocumentRequest request = new KnowledgeDocumentRequest(
                id,
                "Repair guide",
                KnowledgeSourceType.TROUBLESHOOTING_GUIDE,
                "manuals/repair-guide-v1",
                "Check the power connection before inspecting the appliance.");

        var response = service.index(request);

        assertEquals(id, response.documentId());
        assertEquals(1, response.indexedChunks());
        assertEquals(64, response.contentSha256().length());
        verify(embeddingModel).embed(List.of("Check the power connection before inspecting the appliance."));
        verify(vectorStore).upsert(argThat(entries -> entries.size() == 1
                && entries.get(0).document().getMetadata().get("visibility").equals("PUBLIC_TECHNICAL")));
        verify(jdbcTemplate).update(contains("INSERT INTO ai_knowledge_documents"),
                eq(id), eq("Repair guide"), eq("TROUBLESHOOTING_GUIDE"),
                eq("manuals/repair-guide-v1"), eq(response.contentSha256()),
                eq(1), any());
    }

    @Test
    void reindexingWithFewerChunksDeletesOnlyStaleTailChunkIds() {
        UUID id = UUID.randomUUID();
        when(jdbcTemplate.queryForList(anyString(), eq(Integer.class), any()))
                .thenReturn(List.of(3));

        var response = service.index(new KnowledgeDocumentRequest(
                id, "Guide", KnowledgeSourceType.TECHNICAL_MANUAL, "manuals/one",
                "One two three four five six."));

        assertEquals(1, response.indexedChunks());
        verify(vectorStore).delete(org.mockito.ArgumentMatchers.<List<String>>argThat(ids -> ids.size() == 2));
    }

    @Test
    void chunkingUsesOverlapAndDoesNotCreateEmptyTrailingChunk() {
        String content = String.join(" ", java.util.Collections.nCopies(650, "word"));
        List<String> chunks = KnowledgeDocumentIndexingService.splitIntoChunks(content);

        assertEquals(3, chunks.size());
        assertTrue(chunks.get(0).split(" ").length <= 300);
        assertTrue(chunks.get(1).startsWith("word word"));
        assertFalse(chunks.get(2).isBlank());
    }

    @Test
    void rejectsEmbeddingDimensionMismatchBeforeWritingVectors() {
        when(embeddingModel.embed(anyList())).thenReturn(List.of(new float[] {0.1f, 0.2f}));

        KnowledgeDocumentRequest request = new KnowledgeDocumentRequest(
                UUID.randomUUID(), "Guide", KnowledgeSourceType.TECHNICAL_MANUAL,
                "manuals/one", "A valid short technical document.");

        assertThrows(IllegalStateException.class, () -> service.index(request));
        verifyNoInteractions(vectorStore);
    }

    @Test
    void rejectsEmptyContentBeforeCallingEmbeddingProvider() {
        KnowledgeDocumentRequest request = new KnowledgeDocumentRequest(
                UUID.randomUUID(), "Guide", KnowledgeSourceType.TECHNICAL_MANUAL,
                "manuals/one", "  ");

        assertThrows(IllegalArgumentException.class, () -> service.index(request));
        verifyNoInteractions(embeddingModel, vectorStore);
    }
}
