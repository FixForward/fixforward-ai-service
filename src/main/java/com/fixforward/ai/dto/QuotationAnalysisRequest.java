package com.fixforward.ai.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Internal request from Quotation Service. No customer data or authorization decision is carried here. */
public record QuotationAnalysisRequest(
        @NotNull UUID quotationId,
        @NotNull UUID repairRequestId,
        @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
        @NotNull @PositiveOrZero BigDecimal subtotal,
        @NotNull @PositiveOrZero BigDecimal tax,
        @NotNull @PositiveOrZero BigDecimal total,
        @NotEmpty List<@Valid Item> items) {

    public record Item(
            @NotBlank String kind,
            @NotBlank String description,
            @NotNull @Positive BigDecimal quantity,
            @NotNull @PositiveOrZero BigDecimal unitPrice,
            @NotNull @PositiveOrZero BigDecimal lineTotal) {}
}
