package com.fixforward.ai.domain.enums;

/**
 * Stable failure stages exposed by AI repair assessment failure events.
 */
public enum AiAssessmentFailureStage {

    /**
     * The AI provider invocation failed.
     */
    PROVIDER_CALL,

    /**
     * The provider response could not be converted into structured output.
     */
    STRUCTURED_OUTPUT,

    /**
     * Structured assessment fields or response envelope failed validation.
     */
    ASSESSMENT_VALIDATION
}