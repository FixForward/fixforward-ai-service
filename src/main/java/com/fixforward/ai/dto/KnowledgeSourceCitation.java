package com.fixforward.ai.dto;

import java.util.UUID;

public record KnowledgeSourceCitation(
        UUID documentId,
        String title,
        String sourceType,
        String sourceReference) {
}
