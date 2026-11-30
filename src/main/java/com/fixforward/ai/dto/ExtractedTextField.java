package com.fixforward.ai.dto;

import java.math.BigDecimal;

/**
 * A text-valued extraction result with advisory confidence and source evidence.
 * Missing or ambiguous information must use null value and null evidence.
 */
public record ExtractedTextField(
        String value,
        BigDecimal confidence,
        String evidence) {
}
