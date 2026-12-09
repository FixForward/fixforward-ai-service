package com.fixforward.ai.dto;

/** Advisory wording only; deterministic lifecycle calculations remain authoritative. */
public record LifecycleExplanationResponse(
        String summary,
        String recommendation,
        String disclaimer) {
}
