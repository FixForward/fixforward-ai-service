package com.fixforward.ai.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fixforward.ai.dto.QuotationAnalysisRequest;
import com.fixforward.ai.dto.QuotationAnalysisResponse;
import com.fixforward.ai.prompt.QuotationAnalysisPromptService;
import com.fixforward.ai.structured.StructuredOutputService;

class QuotationAnalysisOrchestrationServiceTests {

    private QuotationAnalysisPromptService promptService;
    private StructuredOutputService structuredOutputService;
    private QuotationAnalysisOrchestrationService service;

    @BeforeEach
    void setUp() {
        promptService = mock(QuotationAnalysisPromptService.class);
        structuredOutputService = mock(StructuredOutputService.class);
        service = new QuotationAnalysisOrchestrationService(promptService, structuredOutputService);
        when(promptService.renderSystemPrompt()).thenReturn("system prompt");
        when(promptService.buildUserPrompt(any())).thenReturn("quotation JSON");
    }

    @Test
    void returnsAdvisoryAnalysisAndDisclaimer() {
        var request = request();
        var generated = new QuotationAnalysisResponse(
                "Two line items", "Labour is the larger item", "Insufficient warranty detail",
                List.of("Warranty scope missing"), List.of("Confirm warranty duration"),
                "Ask for clarification before deciding", "model supplied");
        when(structuredOutputService.generate(anyString(), anyString(),
                eq(QuotationAnalysisResponse.class), any())).thenReturn(generated);

        var result = service.analyze(request);

        assertEquals("Two line items", result.summary());
        assertEquals("Ask for clarification before deciding", result.recommendation());
        assertTrue(result.disclaimer().contains("advisory only"));
        assertEquals(List.of("Warranty scope missing"), result.risks());
    }

    @Test
    void rejectsIncompleteModelResponse() {
        when(structuredOutputService.generate(anyString(), anyString(),
                eq(QuotationAnalysisResponse.class), any()))
                .thenReturn(new QuotationAnalysisResponse("", "price", "value", List.of(), List.of(), "next", ""));
        assertThrows(InvalidAiQuotationAnalysisException.class, () -> service.analyze(request()));
    }

    @Test
    void convertsProviderFailureToSafeDomainException() {
        when(structuredOutputService.generate(anyString(), anyString(),
                eq(QuotationAnalysisResponse.class), any())).thenThrow(new RuntimeException("secret detail"));
        var exception = assertThrows(AiProviderException.class, () -> service.analyze(request()));
        assertEquals("AI quotation analysis is temporarily unavailable.", exception.getMessage());
    }

    @Test
    void rejectsMissingQuotationData() {
        assertThrows(IllegalArgumentException.class, () -> service.analyze(null));
    }

    private QuotationAnalysisRequest request() {
        var item = new QuotationAnalysisRequest.Item(
                "PART", "Replacement pump", BigDecimal.ONE,
                new BigDecimal("120.00"), new BigDecimal("120.00"));
        return new QuotationAnalysisRequest(
                UUID.randomUUID(), UUID.randomUUID(), "EUR",
                new BigDecimal("120.00"), new BigDecimal("24.00"),
                new BigDecimal("144.00"), List.of(item));
    }
}
