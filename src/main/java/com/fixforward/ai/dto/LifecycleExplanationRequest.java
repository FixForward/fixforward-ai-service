package com.fixforward.ai.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Deterministic Lifecycle output supplied for narrative explanation only. */
public record LifecycleExplanationRequest(
        @NotNull UUID assessmentId,
        @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
        @NotEmpty List<@Valid Option> options) {

    public record Option(
            @NotBlank String type,
            @NotNull Boolean feasible,
            @NotBlank String calculationStatus,
            Integer rank,
            @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal score,
            BigDecimal estimatedValue,
            @NotBlank String explanation) {}
}
