package com.fixforward.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Internal AI Service input for a repair assessment.
 *
 * This is not a RabbitMQ event contract. The event adapter will map
 * the jointly approved event into this internal request in a later task.
 */
public record RepairAssessmentRequest(
        @NotNull UUID repairRequestId,
        @NotBlank @Size(max = 4000) String reportedIssue,
        @Size(max = 150) String productCategory,
        @Size(max = 150) String brand,
        @Size(max = 150) String model,
        @Size(max = 20) List<@NotBlank @Size(max = 1000) String> symptoms,
        @Size(max = 20) List<@NotBlank @Size(max = 1000) String> attemptedTroubleshooting) {

    public RepairAssessmentRequest {
        symptoms = symptoms == null ? List.of() : List.copyOf(symptoms);
        attemptedTroubleshooting = attemptedTroubleshooting == null
                ? List.of()
                : List.copyOf(attemptedTroubleshooting);
    }
}