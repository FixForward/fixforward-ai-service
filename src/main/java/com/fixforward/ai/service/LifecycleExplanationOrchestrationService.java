package com.fixforward.ai.service;

import com.fixforward.ai.domain.enums.AiUsageOperation;
import com.fixforward.ai.dto.AiUsageContext;
import com.fixforward.ai.dto.LifecycleExplanationRequest;
import com.fixforward.ai.dto.LifecycleExplanationResponse;
import com.fixforward.ai.prompt.LifecycleExplanationPromptService;
import com.fixforward.ai.structured.StructuredOutputService;
import com.fixforward.ai.validation.LifecycleExplanationResponseValidator;
import org.springframework.stereotype.Service;

/** Generates advisory text only; Lifecycle Service remains authoritative for all decisions. */
@Service
public class LifecycleExplanationOrchestrationService {
    private static final String DISCLAIMER =
            "AI-generated explanation is advisory only. Deterministic calculations and feasibility decisions remain authoritative.";

    private final LifecycleExplanationPromptService promptService;
    private final StructuredOutputService structuredOutputService;
    private final LifecycleExplanationResponseValidator validator;

    public LifecycleExplanationOrchestrationService(
            LifecycleExplanationPromptService promptService,
            StructuredOutputService structuredOutputService,
            LifecycleExplanationResponseValidator validator) {
        this.promptService = promptService;
        this.structuredOutputService = structuredOutputService;
        this.validator = validator;
    }

    public LifecycleExplanationResponse explain(LifecycleExplanationRequest request) {
        if (request == null || request.assessmentId() == null || request.options() == null
                || request.options().isEmpty()) {
            throw new IllegalArgumentException("Assessment ID and calculated options are required.");
        }
        final LifecycleExplanationResponse generated;
        try {
            generated = structuredOutputService.generate(
                    promptService.renderSystemPrompt(),
                    promptService.buildUserPrompt(request),
                    LifecycleExplanationResponse.class,
                    new AiUsageContext(AiUsageOperation.LIFECYCLE_EXPLANATION,
                            request.assessmentId(), null, 1));
        } catch (RuntimeException exception) {
            throw new AiProviderException("AI lifecycle explanation is temporarily unavailable.", exception);
        }
        validator.validate(generated, request);
        return new LifecycleExplanationResponse(
                generated.summary(), generated.optionExplanations(),
                generated.limitations(), DISCLAIMER);
    }
}
