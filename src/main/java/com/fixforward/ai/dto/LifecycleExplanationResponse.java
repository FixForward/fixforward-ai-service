package com.fixforward.ai.dto;

import java.util.List;

/** Narrative-only response. Deterministic values, feasibility and ranks are not returned by AI. */
public record LifecycleExplanationResponse(
        String summary,
        List<OptionExplanation> optionExplanations,
        List<String> limitations,
        String disclaimer) {

    public record OptionExplanation(String type, String explanation) {}
}
