package com.fixforward.ai.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.Instant;
import java.util.UUID;

/**
 * AI Service response after a repair assessment has been validated
 * and persisted successfully.
 */
public record RepairAssessmentResponse(
        @NotNull UUID aiTaskId,
        @NotNull UUID repairRequestId,
        @NotBlank @Pattern(regexp = "1|2") String schemaVersion,
        @NotNull Instant generatedAt,
        @NotNull @Valid RepairAssessmentFields assessment) {
}