package com.fixforward.ai.service;

import com.fixforward.ai.dto.KnowledgeDocumentIndexedResponse;
import com.fixforward.ai.dto.KnowledgeDocumentRequest;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.EmbeddedDocument;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Indexes approved public technical material. Customer/product records are
 * deliberately excluded until caller identity and ownership contracts are
 * implemented by the owning services.
 */
@Service
public class KnowledgeDocumentIndexingService {

    private static final int CHUNK_WORDS = 300;
    private static final int CHUNK_OVERLAP_WORDS = 40;
    private static final int EMBEDDING_DIMENSIONS = 1536;
    private static final String VISIBILITY = "PUBLIC_TECHNICAL";

    private final VectorStore vectorStore;
    private final EmbeddingModel embeddingModel;
    private final JdbcTemplate jdbcTemplate;

    public KnowledgeDocumentIndexingService(
            VectorStore vectorStore,
            EmbeddingModel embeddingModel,
            JdbcTemplate jdbcTemplate) {
        this.vectorStore = vectorStore;
        this.embeddingModel = embeddingModel;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public KnowledgeDocumentIndexedResponse index(KnowledgeDocumentRequest request) {
        if (request == null || request.content() == null || request.content().isBlank()) {
            throw new IllegalArgumentException("A non-empty knowledge document is required.");
        }

        List<String> chunks = splitIntoChunks(request.content());
        String hash = sha256(request.content());
        int previousChunkCount = jdbcTemplate.queryForList(
                "SELECT chunk_count FROM ai_knowledge_documents WHERE document_id = ?",
                Integer.class,
                request.documentId()).stream().findFirst().orElse(0);

        List<float[]> embeddings = embeddingModel.embed(chunks);
        if (embeddings == null || embeddings.size() != chunks.size()) {
            throw new IllegalStateException("Embedding provider returned an incomplete batch.");
        }

        List<EmbeddedDocument> entries = new ArrayList<>(chunks.size());
        for (int index = 0; index < chunks.size(); index++) {
            String chunk = chunks.get(index);
            float[] embedding = embeddings.get(index);
            if (embedding == null || embedding.length != EMBEDDING_DIMENSIONS) {
                throw new IllegalStateException("Embedding dimension does not match the pgvector schema.");
            }
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("documentId", request.documentId().toString());
            metadata.put("title", request.title());
            metadata.put("sourceType", request.sourceType().name());
            metadata.put("sourceReference", request.sourceReference());
            metadata.put("visibility", VISIBILITY);
            metadata.put("chunkIndex", index);

            String stableId = UUID.nameUUIDFromBytes(
                    (request.documentId() + ":" + index).getBytes(StandardCharsets.UTF_8)).toString();
            Document document = new Document(stableId, chunk, metadata);
            entries.add(new EmbeddedDocument(document, embedding));
        }

        // Upsert is replace-by-id, so retries and re-indexing are idempotent.
        vectorStore.upsert(entries);

        if (previousChunkCount > chunks.size()) {
            List<String> staleIds = new ArrayList<>();
            for (int index = chunks.size(); index < previousChunkCount; index++) {
                staleIds.add(UUID.nameUUIDFromBytes(
                        (request.documentId() + ":" + index).getBytes(StandardCharsets.UTF_8)).toString());
            }
            vectorStore.delete(staleIds);
        }

        Instant indexedAt = Instant.now();
        jdbcTemplate.update("""
                INSERT INTO ai_knowledge_documents
                    (document_id, title, source_type, source_reference, content_sha256, chunk_count, indexed_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (document_id) DO UPDATE SET
                    title = EXCLUDED.title,
                    source_type = EXCLUDED.source_type,
                    source_reference = EXCLUDED.source_reference,
                    content_sha256 = EXCLUDED.content_sha256,
                    chunk_count = EXCLUDED.chunk_count,
                    indexed_at = EXCLUDED.indexed_at
                """,
                request.documentId(),
                request.title(),
                request.sourceType().name(),
                request.sourceReference(),
                hash,
                chunks.size(),
                Timestamp.from(indexedAt));

        return new KnowledgeDocumentIndexedResponse(
                request.documentId(), chunks.size(), hash, indexedAt);
    }

    static List<String> splitIntoChunks(String content) {
        String normalized = content.trim().replaceAll("\\s+", " ");
        String[] words = normalized.split(" ");
        List<String> chunks = new ArrayList<>();
        int start = 0;
        while (start < words.length) {
            int end = Math.min(start + CHUNK_WORDS, words.length);
            chunks.add(String.join(" ", java.util.Arrays.copyOfRange(words, start, end)));
            if (end == words.length) {
                break;
            }
            start = end - CHUNK_OVERLAP_WORDS;
        }
        return chunks;
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }
}
