package com.fixforward.ai.dto;

import java.math.BigDecimal;

/** Integer-valued extracted fact, currently used for warranty period in months. */
public record ExtractedIntegerField(
        Integer value,
        BigDecimal confidence,
        String evidence) {
}
