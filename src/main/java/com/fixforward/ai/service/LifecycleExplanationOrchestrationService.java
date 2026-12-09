package com.fixforward.ai.service;

import com.fixforward.ai.domain.enums.AiUsageOperation;
import com.fixforward.ai.dto.AiUsageContext;
import com.fixforward.ai.dto.LifecycleExplanationRequest;
import com.fixforward.ai.dto.LifecycleExplanationResponse;
import com.fixforward.ai.prompt.LifecycleExplanationPromptService;
import com.fixforward.ai.structured.StructuredOutputService;
import org.springframework.stereotype.Service;

@Service
public class LifecycleExplanationOrchestrationService {

    private static final String DISCLAIMER =
            "AI-generated wording is advisory only. Deterministic values and feasibility rules are authoritative.";

    private final LifecycleExplanationPromptService promptService;
    private final StructuredOutputService structuredOutputService;

    public LifecycleExplanationOrchestrationService(
            LifecycleExplanationPromptService promptService,
            StructuredOutputService structuredOutputService) {
        this.promptService = promptService;
        this.structuredOutputService = structuredOutputService;
    }

    public LifecycleExplanationResponse explain(LifecycleExplanationRequest request) {
        final LifecycleExplanationResponse generated;
        try {
            generated = structuredOutputService.generate(
                    promptService.renderSystemPrompt(),
                    promptService.buildUserPrompt(request),
                    LifecycleExplanationResponse.class,
                    new AiUsageContext(
                            AiUsageOperation.LIFECYCLE_EXPLANATION,
                            request.assessmentId(),
                            null,
                            1));
        } catch (RuntimeException exception) {
            throw new AiProviderException("AI lifecycle explanation is temporarily unavailable.", exception);
        }

        if (generated == null || blank(generated.summary()) || blank(generated.recommendation())) {
            throw new InvalidAiLifecycleExplanationException(
                    "AI lifecycle explanation was incomplete.");
        }

        return new LifecycleExplanationResponse(
                generated.summary(),
                generated.recommendation(),
                DISCLAIMER);
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
