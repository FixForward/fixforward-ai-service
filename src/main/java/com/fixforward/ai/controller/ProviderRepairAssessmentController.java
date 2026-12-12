package com.fixforward.ai.controller;

import java.util.UUID;

import com.fixforward.ai.dto.ProviderRepairAssessmentResponse;
import com.fixforward.ai.service.ProviderRepairAssessmentQueryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Internal Matching Service endpoint; provider users never call this directly. */
@RestController
@RequestMapping("/internal/v1/assessments")
public class ProviderRepairAssessmentController {
    private final ProviderRepairAssessmentQueryService queryService;

    public ProviderRepairAssessmentController(ProviderRepairAssessmentQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/{assessmentId}/provider-summary")
    public ProviderRepairAssessmentResponse getProviderSummary(
            @PathVariable UUID assessmentId,
            @RequestParam UUID repairRequestId) {
        return queryService.getProviderSummary(assessmentId, repairRequestId);
    }
}
