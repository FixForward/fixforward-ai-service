package com.fixforward.ai.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Typed response returned by AI Service for invoice/warranty extraction.
 * AI output is advisory and is never verified product data; Document Service
 * must persist it as pending customer confirmation after its own validation.
 */
public record DocumentExtractionResponse(
        @NotNull UUID documentId,
        @NotNull DocumentExtractionType documentType,
        @NotBlank String schemaVersion,
        @NotNull DocumentExtractionFields fields) {
}
