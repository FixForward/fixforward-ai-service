package com.fixforward.ai.service;

import com.fixforward.ai.domain.enums.AiUsageOperation;
import com.fixforward.ai.dto.LifecycleExplanationRequest;
import com.fixforward.ai.dto.LifecycleExplanationResponse;
import com.fixforward.ai.prompt.LifecycleExplanationPromptService;
import com.fixforward.ai.structured.StructuredOutputService;
import com.fixforward.ai.validation.InvalidLifecycleExplanationException;
import com.fixforward.ai.validation.LifecycleExplanationResponseValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LifecycleExplanationOrchestrationServiceTests {
    private LifecycleExplanationPromptService promptService;
    private StructuredOutputService structuredOutputService;
    private LifecycleExplanationOrchestrationService service;

    @BeforeEach
    void setUp() {
        promptService = mock(LifecycleExplanationPromptService.class);
        structuredOutputService = mock(StructuredOutputService.class);
        service = new LifecycleExplanationOrchestrationService(
                promptService, structuredOutputService, new LifecycleExplanationResponseValidator());
        when(promptService.renderSystemPrompt()).thenReturn("trusted system prompt");
        when(promptService.buildUserPrompt(any())).thenReturn("assessment JSON");
    }

    @Test
    void returnsNarrativeOnlyAndServerOwnedDisclaimer() {
        var request = request();
        when(structuredOutputService.generate(anyString(), anyString(),
                eq(LifecycleExplanationResponse.class), any()))
                .thenReturn(validResponse());

        var response = service.explain(request);

        assertEquals("The evidence supports comparing repair and replacement.", response.summary());
        assertEquals(List.of("REPAIR", "REPLACE"),
                response.optionExplanations().stream().map(LifecycleExplanationResponse.OptionExplanation::type).toList());
        assertTrue(response.disclaimer().contains("Deterministic calculations"));
        verify(structuredOutputService).generate(anyString(), anyString(),
                eq(LifecycleExplanationResponse.class),
                argThat(context -> context.operation() == AiUsageOperation.LIFECYCLE_EXPLANATION
                        && context.correlationId().equals(request.assessmentId())));
    }

    @Test
    void rejectsResponseThatOmitsOrDuplicatesAnOption() {
        var invalid = new LifecycleExplanationResponse("Trade-offs are explained.",
                List.of(new LifecycleExplanationResponse.OptionExplanation("REPAIR", "Repair has evidence.")),
                List.of(), null);
        when(structuredOutputService.generate(anyString(), anyString(),
                eq(LifecycleExplanationResponse.class), any())).thenReturn(invalid);
        assertThrows(InvalidLifecycleExplanationException.class, () -> service.explain(request()));
    }

    @Test
    void rejectsNumericClaimsThatCouldConflictWithDeterministicResults() {
        var invalid = new LifecycleExplanationResponse("Repair saves 100.",
                List.of(
                        new LifecycleExplanationResponse.OptionExplanation("REPAIR", "Repair has evidence."),
                        new LifecycleExplanationResponse.OptionExplanation("REPLACE", "Replacement is a baseline.")),
                List.of(), null);
        when(structuredOutputService.generate(anyString(), anyString(),
                eq(LifecycleExplanationResponse.class), any())).thenReturn(invalid);
        assertThrows(InvalidLifecycleExplanationException.class, () -> service.explain(request()));
    }

    @Test
    void wrapsProviderFailureWithoutLeakingProviderDetails() {
        when(structuredOutputService.generate(anyString(), anyString(),
                eq(LifecycleExplanationResponse.class), any()))
                .thenThrow(new IllegalStateException("provider credential detail"));
        var error = assertThrows(AiProviderException.class, () -> service.explain(request()));
        assertEquals("AI lifecycle explanation is temporarily unavailable.", error.getMessage());
    }

    private LifecycleExplanationRequest request() {
        return new LifecycleExplanationRequest(UUID.randomUUID(), "INR", List.of(
                new LifecycleExplanationRequest.Option("REPAIR", true, "EVALUABLE", 1,
                        new BigDecimal("100.00"), new BigDecimal("7500.00"), "Evidence supports repair."),
                new LifecycleExplanationRequest.Option("REPLACE", true, "EVALUABLE", 2,
                        new BigDecimal("0.00"), new BigDecimal("0.00"), "Replacement is the baseline.")));
    }

    private LifecycleExplanationResponse validResponse() {
        return new LifecycleExplanationResponse(
                "The evidence supports comparing repair and replacement.",
                List.of(
                        new LifecycleExplanationResponse.OptionExplanation("REPAIR", "Repair has sourced evidence."),
                        new LifecycleExplanationResponse.OptionExplanation("REPLACE", "Replacement is the comparison baseline.")),
                List.of("The assessment does not establish long-term product reliability."), "model disclaimer");
    }
}
