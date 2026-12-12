package com.fixforward.ai.dto;

import java.time.Instant;
import java.util.UUID;

/** Validated repair assessment fields safe for a provider already matched to the request. */
public record ProviderRepairAssessmentResponse(
        UUID assessmentId,
        UUID repairRequestId,
        String schemaVersion,
        Instant generatedAt,
        RepairAssessmentFields assessment) {
}
