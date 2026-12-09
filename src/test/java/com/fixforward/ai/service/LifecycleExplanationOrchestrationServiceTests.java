package com.fixforward.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fixforward.ai.domain.enums.AiUsageOperation;
import com.fixforward.ai.dto.AiUsageContext;
import com.fixforward.ai.dto.LifecycleExplanationRequest;
import com.fixforward.ai.dto.LifecycleExplanationResponse;
import com.fixforward.ai.prompt.LifecycleExplanationPromptService;
import com.fixforward.ai.structured.StructuredOutputService;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LifecycleExplanationOrchestrationServiceTests {

    @Mock
    LifecycleExplanationPromptService promptService;

    @Mock
    StructuredOutputService structuredOutputService;

    @InjectMocks
    LifecycleExplanationOrchestrationService service;

    @Test
    void explainsDeterministicOptionsAndRecordsSafeUsageContext() {
        UUID assessmentId = UUID.randomUUID();
        var request = new LifecycleExplanationRequest(
                assessmentId,
                UUID.randomUUID(),
                new BigDecimal("80"),
                new BigDecimal("2"),
                "EUR",
                List.of(new LifecycleExplanationRequest.Option(
                        "REPAIR", 1, true, new BigDecimal("400.00"), "Repair saves the supplied amount.")));
        when(promptService.renderSystemPrompt()).thenReturn("system prompt");
        when(promptService.buildUserPrompt(request)).thenReturn("serialized input");
        when(structuredOutputService.generate(
                anyString(), anyString(), eq(LifecycleExplanationResponse.class), any(AiUsageContext.class)))
                .thenReturn(new LifecycleExplanationResponse("Summary", "Consider repair.", "model disclaimer"));

        LifecycleExplanationResponse response = service.explain(request);

        assertThat(response.summary()).isEqualTo("Summary");
        assertThat(response.recommendation()).isEqualTo("Consider repair.");
        assertThat(response.disclaimer()).contains("advisory only");
        ArgumentCaptor<AiUsageContext> context = ArgumentCaptor.forClass(AiUsageContext.class);
        verify(structuredOutputService).generate(
                eq("system prompt"), eq("serialized input"), eq(LifecycleExplanationResponse.class), context.capture());
        assertThat(context.getValue().operation()).isEqualTo(AiUsageOperation.LIFECYCLE_EXPLANATION);
        assertThat(context.getValue().correlationId()).isEqualTo(assessmentId);
    }

    @Test
    void rejectsIncompleteModelOutput() {
        when(promptService.renderSystemPrompt()).thenReturn("system prompt");
        when(promptService.buildUserPrompt(any())).thenReturn("serialized input");
        when(structuredOutputService.generate(
                anyString(), anyString(), eq(LifecycleExplanationResponse.class), any(AiUsageContext.class)))
                .thenReturn(new LifecycleExplanationResponse(" ", "Recommendation", null));

        assertThatThrownBy(() -> service.explain(request()))
                .isInstanceOf(InvalidAiLifecycleExplanationException.class);
    }

    @Test
    void classifiesProviderFailureWithoutReturningModelFallback() {
        when(promptService.renderSystemPrompt()).thenReturn("system prompt");
        when(promptService.buildUserPrompt(any())).thenReturn("serialized input");
        when(structuredOutputService.generate(
                anyString(), anyString(), eq(LifecycleExplanationResponse.class), any(AiUsageContext.class)))
                .thenThrow(new IllegalStateException("provider offline"));

        assertThatThrownBy(() -> service.explain(request()))
                .isInstanceOf(AiProviderException.class)
                .hasMessage("AI lifecycle explanation is temporarily unavailable.");
    }

    private LifecycleExplanationRequest request() {
        return new LifecycleExplanationRequest(
                UUID.randomUUID(),
                UUID.randomUUID(),
                BigDecimal.TEN,
                BigDecimal.ONE,
                "EUR",
                List.of(new LifecycleExplanationRequest.Option(
                        "REPAIR", 1, true, BigDecimal.TEN, "Repair estimate.")));
    }
}
