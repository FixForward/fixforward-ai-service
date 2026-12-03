package com.fixforward.ai.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * An advisory possible cause, never a confirmed diagnosis.
 */
public record PossibleCause(
        @NotBlank @Size(max = 500) String cause,
        @NotBlank @Size(max = 1000) String reasoning,
        @NotNull
        @DecimalMin("0.0")
        @DecimalMax("1.0")
        BigDecimal confidence) {
}