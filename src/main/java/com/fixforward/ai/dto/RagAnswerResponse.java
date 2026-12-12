package com.fixforward.ai.dto;

import java.util.List;

public record RagAnswerResponse(
        String answer,
        List<KnowledgeSourceCitation> sources,
        boolean grounded) {
}
