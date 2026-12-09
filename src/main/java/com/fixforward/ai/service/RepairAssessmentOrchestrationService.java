package com.fixforward.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.ai.domain.entity.AiTask;
import com.fixforward.ai.domain.enums.AiAssessmentFailureStage;
import com.fixforward.ai.domain.enums.AiTaskStatus;
import com.fixforward.ai.domain.enums.AiUsageOperation;
import com.fixforward.ai.dto.RepairAssessmentFields;
import com.fixforward.ai.dto.AiUsageContext;
import com.fixforward.ai.dto.RepairAssessmentRequest;
import com.fixforward.ai.dto.RepairAssessmentResponse;
import com.fixforward.ai.prompt.RepairAssessmentPromptService;
import com.fixforward.ai.structured.StructuredOutputService;
import com.fixforward.ai.validation.RepairAssessmentResponseValidator;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/**
 * Coordinates repair assessment generation and validation.
 *
 * AI task lifecycle transitions and persistence are delegated to
 * AssessmentTaskLifecycleService, whose operations commit independently.
 * No RabbitMQ event contract is defined or consumed here.
 */
@Service
public class RepairAssessmentOrchestrationService {

    private static final String SCHEMA_VERSION = "2";
    private static final String PROVIDER_ERROR_CODE = "AI_PROVIDER_ERROR";
    private static final String INVALID_RESPONSE_ERROR_CODE = "INVALID_AI_RESPONSE";

    private final RepairAssessmentPromptService promptService;
    private final StructuredOutputService structuredOutputService;
    private final RepairAssessmentResponseValidator responseValidator;
    private final AssessmentTaskLifecycleService lifecycleService;
    private final ObjectMapper objectMapper;

    public RepairAssessmentOrchestrationService(
            RepairAssessmentPromptService promptService,
            StructuredOutputService structuredOutputService,
            RepairAssessmentResponseValidator responseValidator,
            AssessmentTaskLifecycleService lifecycleService,
            ObjectMapper objectMapper) {
        this.promptService = promptService;
        this.structuredOutputService = structuredOutputService;
        this.responseValidator = responseValidator;
        this.lifecycleService = lifecycleService;
        this.objectMapper = objectMapper;
    }

    /**
     * Generates and persists an advisory repair assessment.
     *
     * Completed tasks are returned idempotently. A due retry reuses its
     * existing AI task. Provider and generated-response failures are recorded
     * by the lifecycle service before the safe exception is propagated.
     */
    public RepairAssessmentResponse assess(RepairAssessmentRequest request) {
        responseValidator.validateRequest(request);

        UUID repairRequestId = request.repairRequestId();

        // Prepare local prompt resources before opening an attempt. A prompt
        // configuration/resource failure must not strand a task in PROCESSING.
        String systemPrompt = promptService.renderSystemPrompt();
        String userPrompt = promptService.buildUserPrompt(request);

        AiTask task = startAttemptWithInsertRaceRecovery(repairRequestId);

        if (task.getStatus() == AiTaskStatus.COMPLETED) {
            return lifecycleService.loadCompletedAssessment(task.getId());
        }

        if (task.getStatus() != AiTaskStatus.PROCESSING || task.getId() == null) {
            throw new IllegalStateException(
                    "AI task did not enter a valid processing state.");
        }

        final RepairAssessmentFields fields;
        try {
            AiUsageContext usageContext = new AiUsageContext(
                    AiUsageOperation.REPAIR_ASSESSMENT,
                    repairRequestId,
                    task.getId(),
                    task.getAttemptCount());

            fields = structuredOutputService.generate(
                    systemPrompt,
                    userPrompt,
                    RepairAssessmentFields.class,
                    usageContext);
        } catch (com.fixforward.ai.structured.AiProviderCallException exception) {
            lifecycleService.recordFailure(
                    task.getId(),
                    PROVIDER_ERROR_CODE,
                    AiAssessmentFailureStage.PROVIDER_CALL);
            throw new AiProviderException(
                    "AI provider did not return a usable repair assessment.",
                    exception);
        } catch (com.fixforward.ai.structured.InvalidStructuredOutputException exception) {
            lifecycleService.recordFailure(
                    task.getId(),
                    INVALID_RESPONSE_ERROR_CODE,
                    AiAssessmentFailureStage.STRUCTURED_OUTPUT);
            throw new InvalidRepairAssessmentResponseException(
                    "AI repair assessment could not be converted into valid structured output.",
                    exception);
        }

        try {
            responseValidator.validateFields(fields);
        } catch (IllegalArgumentException exception) {
            lifecycleService.recordFailure(
                    task.getId(),
                    INVALID_RESPONSE_ERROR_CODE,
                    AiAssessmentFailureStage.ASSESSMENT_VALIDATION);
            throw new InvalidRepairAssessmentResponseException(
                    "AI repair assessment failed schema or field validation.",
                    exception);
        }

        Instant generatedAt = Instant.now();
        RepairAssessmentResponse response = new RepairAssessmentResponse(
                task.getId(),
                repairRequestId,
                SCHEMA_VERSION,
                generatedAt,
                fields);

        try {
            responseValidator.validateResponse(response);
        } catch (IllegalArgumentException exception) {
            lifecycleService.recordFailure(
                    task.getId(),
                    INVALID_RESPONSE_ERROR_CODE,
                    AiAssessmentFailureStage.ASSESSMENT_VALIDATION);
            throw new InvalidRepairAssessmentResponseException(
                    "AI repair assessment response failed validation.",
                    exception);
        }

        JsonNode payload = objectMapper.valueToTree(fields);
        return lifecycleService.completeAttempt(response, payload);
    }

    /**
     * A unique constraint protects the initial task insert. If two first-time
     * requests race, the losing insert is retried once so it can observe and
     * lock the task created by the winner instead of calling the model twice.
     */
    private AiTask startAttemptWithInsertRaceRecovery(UUID repairRequestId) {
        try {
            return lifecycleService.startAttempt(repairRequestId);
        } catch (DataIntegrityViolationException insertRace) {
            return lifecycleService.startAttempt(repairRequestId);
        }
    }
}