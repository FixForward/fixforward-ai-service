package com.fixforward.ai.service;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.fixforward.ai.domain.enums.AiUsageOperation;
import com.fixforward.ai.dto.AiUsageContext;
import com.fixforward.ai.dto.QuotationAnalysisRequest;
import com.fixforward.ai.dto.QuotationAnalysisResponse;
import com.fixforward.ai.prompt.QuotationAnalysisPromptService;
import com.fixforward.ai.structured.StructuredOutputService;

/** Runs advisory AI analysis without recalculating or mutating a quotation. */
@Service
public class QuotationAnalysisOrchestrationService {

    private static final String DISCLAIMER =
            "AI-generated guidance is advisory only. Verify prices and terms with the provider before deciding.";

    private final QuotationAnalysisPromptService promptService;
    private final StructuredOutputService structuredOutputService;

    public QuotationAnalysisOrchestrationService(
            QuotationAnalysisPromptService promptService,
            StructuredOutputService structuredOutputService) {
        this.promptService = promptService;
        this.structuredOutputService = structuredOutputService;
    }

    public QuotationAnalysisResponse analyze(QuotationAnalysisRequest request) {
        if (request == null || request.quotationId() == null || request.repairRequestId() == null
                || request.items() == null || request.items().isEmpty()) {
            throw new IllegalArgumentException("A quotation ID, repair request ID and itemised quotation are required.");
        }

        final QuotationAnalysisResponse generated;
        try {
            generated = structuredOutputService.generate(
                    promptService.renderSystemPrompt(),
                    promptService.buildUserPrompt(request),
                    QuotationAnalysisResponse.class,
                    new AiUsageContext(AiUsageOperation.QUOTATION_ANALYSIS, request.quotationId(), null, 1));
        } catch (RuntimeException exception) {
            throw new AiProviderException("AI quotation analysis is temporarily unavailable.", exception);
        }

        if (generated == null || blank(generated.summary()) || blank(generated.priceAssessment())
                || blank(generated.valueAssessment()) || blank(generated.recommendation())) {
            throw new InvalidAiQuotationAnalysisException("AI quotation analysis was incomplete.");
        }

        return new QuotationAnalysisResponse(
                generated.summary(),
                generated.priceAssessment(),
                generated.valueAssessment(),
                generated.risks() == null ? java.util.List.of() : generated.risks(),
                generated.questionsForProvider() == null ? java.util.List.of() : generated.questionsForProvider(),
                generated.recommendation(),
                DISCLAIMER);
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
