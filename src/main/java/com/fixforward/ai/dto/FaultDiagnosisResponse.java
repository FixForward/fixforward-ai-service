package com.fixforward.ai.dto;

import java.util.List;
import java.util.UUID;

public record FaultDiagnosisResponse(
        UUID repairRequestId,
        String diagnosis,
        List<KnowledgeSourceCitation> sources,
        boolean grounded,
        String disclaimer) {
}
