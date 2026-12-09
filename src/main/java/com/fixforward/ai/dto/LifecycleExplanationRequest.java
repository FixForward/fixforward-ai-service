package com.fixforward.ai.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record LifecycleExplanationRequest(
        @NotNull UUID assessmentId,
        @NotNull UUID productId,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2)
        BigDecimal conditionScore,
        @NotNull @DecimalMin("0") @Digits(integer = 3, fraction = 2) BigDecimal ageYears,
        @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
        @NotEmpty List<@Valid Option> rankedOptions) {

    public record Option(
            @NotBlank String type,
            @Positive int rank,
            boolean feasible,
            @NotNull BigDecimal netValue,
            @NotBlank String deterministicExplanation) {
    }
}
