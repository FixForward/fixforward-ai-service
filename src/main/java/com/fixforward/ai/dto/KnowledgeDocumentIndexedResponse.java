package com.fixforward.ai.dto;

import java.time.Instant;
import java.util.UUID;

public record KnowledgeDocumentIndexedResponse(
        UUID documentId,
        int indexedChunks,
        String contentSha256,
        Instant indexedAt) {
}
