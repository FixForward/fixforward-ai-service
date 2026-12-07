package com.fixforward.ai.dto;

import java.util.List;

/** Advisory analysis only; it must never replace deterministic quotation calculations or customer choice. */
public record QuotationAnalysisResponse(
        String summary,
        String priceAssessment,
        String valueAssessment,
        List<String> risks,
        List<String> questionsForProvider,
        String recommendation,
        String disclaimer) {}
