package com.fixforward.ai.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Internal AI extraction request. Document ownership and source-text retrieval
 * remain the responsibility of Document Service.
 */
public record DocumentExtractionRequest(
        @NotNull UUID documentId,
        @NotNull DocumentExtractionType documentType,
        @NotBlank String extractedText) {
}
