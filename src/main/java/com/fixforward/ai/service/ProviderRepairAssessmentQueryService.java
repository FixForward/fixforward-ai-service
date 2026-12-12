package com.fixforward.ai.service;

import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.ai.domain.entity.AiTaskStatus;
import com.fixforward.ai.domain.entity.RepairAssessment;
import com.fixforward.ai.dto.ProviderRepairAssessmentResponse;
import com.fixforward.ai.dto.RepairAssessmentFields;
import com.fixforward.ai.repository.RepairAssessmentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Provides completed, validated assessment fields to Matching Service for eligible providers. */
@Service
public class ProviderRepairAssessmentQueryService {
    private final RepairAssessmentRepository repository;
    private final ObjectMapper objectMapper;

    public ProviderRepairAssessmentQueryService(
            RepairAssessmentRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public ProviderRepairAssessmentResponse getProviderSummary(UUID assessmentId, UUID repairRequestId) {
        if (assessmentId == null || repairRequestId == null) {
            throw new IllegalArgumentException("assessmentId and repairRequestId are required");
        }
        RepairAssessment assessment = repository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
        if (!repairRequestId.equals(assessment.getAiTask().getRepairRequestId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found for repair request");
        }
        if (assessment.getAiTask().getStatus() != AiTaskStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Assessment is not completed");
        }
        try {
            RepairAssessmentFields fields = objectMapper.treeToValue(
                    assessment.getAssessmentPayload(), RepairAssessmentFields.class);
            return new ProviderRepairAssessmentResponse(
                    assessment.getId(), repairRequestId, assessment.getSchemaVersion(),
                    assessment.getGeneratedAt(), fields);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Persisted validated assessment could not be read", exception);
        }
    }
}
