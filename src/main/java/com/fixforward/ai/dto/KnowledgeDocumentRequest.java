package com.fixforward.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record KnowledgeDocumentRequest(
        @NotNull UUID documentId,
        @NotBlank @Size(max = 200) String title,
        @NotNull KnowledgeSourceType sourceType,
        @NotBlank @Size(max = 500) String sourceReference,
        @NotBlank @Size(max = 100000) String content) {
}
