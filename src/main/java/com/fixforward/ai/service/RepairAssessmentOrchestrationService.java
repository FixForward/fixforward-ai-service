package com.fixforward.ai.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.ai.domain.entity.AiTask;
import com.fixforward.ai.domain.entity.RepairAssessment;
import com.fixforward.ai.domain.enums.AiTaskStatus;
import com.fixforward.ai.domain.enums.AiTaskType;
import com.fixforward.ai.dto.RepairAssessmentFields;
import com.fixforward.ai.dto.RepairAssessmentRequest;
import com.fixforward.ai.dto.RepairAssessmentResponse;
import com.fixforward.ai.prompt.RepairAssessmentPromptService;
import com.fixforward.ai.repository.AiTaskRepository;
import com.fixforward.ai.repository.RepairAssessmentRepository;
import com.fixforward.ai.structured.StructuredOutputService;
import com.fixforward.ai.validation.RepairAssessmentResponseValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Coordinates repair assessment generation, validation, and AI-side persistence.
 *
 * The service accepts an internal request. It does not define or consume
 * a RabbitMQ event contract.
 */
@Service
public class RepairAssessmentOrchestrationService {

    private static final String SCHEMA_VERSION = "1";

    private final RepairAssessmentPromptService promptService;
    private final StructuredOutputService structuredOutputService;
    private final RepairAssessmentResponseValidator responseValidator;
    private final AiTaskRepository aiTaskRepository;
    private final RepairAssessmentRepository repairAssessmentRepository;
    private final ObjectMapper objectMapper;

    public RepairAssessmentOrchestrationService(
            RepairAssessmentPromptService promptService,
            StructuredOutputService structuredOutputService,
            RepairAssessmentResponseValidator responseValidator,
            AiTaskRepository aiTaskRepository,
            RepairAssessmentRepository repairAssessmentRepository,
            ObjectMapper objectMapper) {
        this.promptService = promptService;
        this.structuredOutputService = structuredOutputService;
        this.responseValidator = responseValidator;
        this.aiTaskRepository = aiTaskRepository;
        this.repairAssessmentRepository = repairAssessmentRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Generates and persists an advisory repair assessment.
     *
     * A completed task is idempotently returned from persistence.
     * Retry and permanent-failure transitions remain outside this task.
     */
    @Transactional
    public RepairAssessmentResponse assess(RepairAssessmentRequest request) {
        responseValidator.validateRequest(request);

        UUID repairRequestId = request.repairRequestId();

        AiTask task = aiTaskRepository
                .findByRepairRequestIdAndTaskType(
                        repairRequestId,
                        AiTaskType.REPAIR_ASSESSMENT)
                .orElseGet(() -> new AiTask(
                        repairRequestId,
                        AiTaskType.REPAIR_ASSESSMENT));

        if (task.getStatus() == AiTaskStatus.COMPLETED) {
            return loadCompletedAssessment(task);
        }

        if (task.getStatus() != AiTaskStatus.PENDING) {
            throw new IllegalStateException(
                    "The assessment task is not pending. Retry and failure handling "
                            + "is managed by the later retry orchestration task.");
        }

        task.markProcessing(Instant.now());
        task = aiTaskRepository.save(task);

        if (task.getId() == null) {
            throw new IllegalStateException(
                    "The AI task identifier was not generated during persistence.");
        }

        String systemPrompt = promptService.renderSystemPrompt();
        String userPrompt = promptService.buildUserPrompt(request);

        final RepairAssessmentFields fields;
        try {
            fields = structuredOutputService.generate(
                    systemPrompt,
                    userPrompt,
                    RepairAssessmentFields.class);
        } catch (RuntimeException exception) {
            throw new AiProviderException(
                    "AI provider did not return a usable repair assessment.",
                    exception);
        }

        try {
            responseValidator.validateFields(fields);
        } catch (IllegalArgumentException exception) {
            throw new InvalidRepairAssessmentResponseException(
                    "AI repair assessment failed schema or field validation.",
                    exception);
        }

        Instant generatedAt = Instant.now();
        JsonNode payload = objectMapper.valueToTree(fields);

        RepairAssessmentResponse response = new RepairAssessmentResponse(
                task.getId(),
                repairRequestId,
                SCHEMA_VERSION,
                generatedAt,
                fields);

        try {
            responseValidator.validateResponse(response);
        } catch (IllegalArgumentException exception) {
            throw new InvalidRepairAssessmentResponseException(
                    "AI repair assessment response failed validation.",
                    exception);
        }

        RepairAssessment assessment = new RepairAssessment(
                task,
                SCHEMA_VERSION,
                payload,
                generatedAt);

        repairAssessmentRepository.save(assessment);

        task.markCompleted(Instant.now());
        aiTaskRepository.save(task);

        return response;
    }

    private RepairAssessmentResponse loadCompletedAssessment(AiTask task) {
        if (task.getId() == null) {
            throw new IllegalStateException(
                    "Completed AI task has no identifier.");
        }

        RepairAssessment storedAssessment = repairAssessmentRepository
                .findByAiTask_Id(task.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Completed AI task has no persisted assessment."));

        final RepairAssessmentFields fields;
        try {
            fields = objectMapper.treeToValue(
                    storedAssessment.getAssessmentPayload(),
                    RepairAssessmentFields.class);

            responseValidator.validateFields(fields);

            RepairAssessmentResponse response = new RepairAssessmentResponse(
                    task.getId(),
                    task.getRepairRequestId(),
                    storedAssessment.getSchemaVersion(),
                    storedAssessment.getGeneratedAt(),
                    fields);

            responseValidator.validateResponse(response);
            return response;

        } catch (JsonProcessingException | IllegalArgumentException exception) {
            throw new InvalidRepairAssessmentResponseException(
                    "Persisted repair assessment could not be read or validated.",
                    exception);
        }
    }
}