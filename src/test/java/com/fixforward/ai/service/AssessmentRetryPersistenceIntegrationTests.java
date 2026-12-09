package com.fixforward.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.ai.domain.entity.AiEventOutbox;
import com.fixforward.ai.domain.entity.AiTask;
import com.fixforward.ai.domain.enums.AiTaskStatus;
import com.fixforward.ai.domain.enums.AiTaskType;
import com.fixforward.ai.dto.PossibleCause;
import com.fixforward.ai.dto.RepairAssessmentFields;
import com.fixforward.ai.dto.RepairAssessmentResponse;
import com.fixforward.ai.dto.RepairAssessmentRequest;
import com.fixforward.ai.repository.AiEventOutboxRepository;
import com.fixforward.ai.repository.AiTaskRepository;
import com.fixforward.ai.repository.RepairAssessmentRepository;
import com.fixforward.ai.structured.StructuredOutputService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Verifies that lifecycle state changes commit to PostgreSQL even when
 * assessment orchestration subsequently propagates a safe runtime exception.
 */
@SpringBootTest
class AssessmentRetryPersistenceIntegrationTests {

    @Autowired
    private RepairAssessmentOrchestrationService orchestrationService;

    @Autowired
    private AssessmentTaskLifecycleService lifecycleService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AiTaskRepository aiTaskRepository;

    @Autowired
    private RepairAssessmentRepository repairAssessmentRepository;

    @MockitoSpyBean
    private AiEventOutboxRepository outboxRepository;

    @MockitoBean
    private StructuredOutputService structuredOutputService;

    private UUID repairRequestId;

    @AfterEach
    void cleanUpTestTask() {
        if (repairRequestId == null) {
            return;
        }

        outboxRepository.deleteAll(
                outboxRepository.findByCorrelationId(repairRequestId));

        aiTaskRepository.findByRepairRequestIdAndTaskType(
                repairRequestId,
                AiTaskType.REPAIR_ASSESSMENT).ifPresent(task -> {
                    repairAssessmentRepository.findByAiTask_Id(task.getId())
                            .ifPresent(repairAssessmentRepository::delete);
                    aiTaskRepository.delete(task);
                });
    }

    @Test
    void providerFailureCommitsRetryStateBeforeSafeExceptionReturns() {
        repairRequestId = UUID.randomUUID();

        when(structuredOutputService.generate(
                anyString(),
                anyString(),
                eq(RepairAssessmentFields.class), any(com.fixforward.ai.dto.AiUsageContext.class)))
                .thenThrow(new com.fixforward.ai.structured.AiProviderCallException("AI provider call failed.", new IllegalStateException("sensitive provider response must not be persisted")));

        AiProviderException exception = assertThrows(
                AiProviderException.class,
                () -> orchestrationService.assess(validRequest()));

        assertEquals(
                "AI provider did not return a usable repair assessment.",
                exception.getMessage());

        AiTask persistedTask = findTask();
        assertEquals(AiTaskStatus.RETRYING, persistedTask.getStatus());
        assertEquals(1, persistedTask.getAttemptCount());
        assertEquals("AI_PROVIDER_ERROR", persistedTask.getLastErrorCode());
        assertNotNull(persistedTask.getNextRetryAt());
        assertTrue(persistedTask.getNextRetryAt().isAfter(Instant.now()));
        assertNull(persistedTask.getFailedAt());
        assertFalse(persistedTask.getLastErrorCode().contains("sensitive"));

        assertTrue(
                outboxRepository.findByCorrelationId(repairRequestId).isEmpty(),
                "An intermediate RETRYING state must not emit a failure event.");

        assertThrows(
                AssessmentRetryNotDueException.class,
                () -> orchestrationService.assess(validRequest()));

        verify(structuredOutputService, times(1)).generate(
                anyString(),
                anyString(),
                eq(RepairAssessmentFields.class), any(com.fixforward.ai.dto.AiUsageContext.class));
    }

    @Test
    void finalProviderFailureCommitsTerminalFailedState() {
        repairRequestId = UUID.randomUUID();

        Instant past = Instant.now().minusSeconds(600);
        AiTask task = new AiTask(
                repairRequestId,
                AiTaskType.REPAIR_ASSESSMENT);
        task.markProcessing(past);
        task.scheduleRetry(past.plusSeconds(1), "AI_PROVIDER_ERROR");
        task.markProcessing(past.plusSeconds(2));
        task.scheduleRetry(past.plusSeconds(3), "AI_PROVIDER_ERROR");
        aiTaskRepository.saveAndFlush(task);

        when(structuredOutputService.generate(
                anyString(),
                anyString(),
                eq(RepairAssessmentFields.class), any(com.fixforward.ai.dto.AiUsageContext.class)))
                .thenThrow(new com.fixforward.ai.structured.AiProviderCallException("AI provider call failed.", new IllegalStateException("provider unavailable")));

        assertThrows(
                AiProviderException.class,
                () -> orchestrationService.assess(validRequest()));

        AiTask persistedTask = findTask();
        assertEquals(AiTaskStatus.FAILED, persistedTask.getStatus());
        assertEquals(3, persistedTask.getAttemptCount());
        assertEquals("AI_PROVIDER_ERROR", persistedTask.getLastErrorCode());
        assertNotNull(persistedTask.getFailedAt());
        assertNull(persistedTask.getNextRetryAt());

        List<AiEventOutbox> failureEvents =
                outboxRepository.findByCorrelationId(repairRequestId);

        assertEquals(1, failureEvents.size());

        AiEventOutbox failureEvent = failureEvents.getFirst();
        JsonNode failureEnvelope = failureEvent.getEventPayload();
        JsonNode failureData = failureEnvelope.path("data");

        assertEquals("AIRepairAssessmentFailed", failureEvent.getEventName());
        assertEquals("AIRepairAssessmentFailed", failureEnvelope.path("eventName").asText());
        assertEquals("ai.repair-assessment.failed.v1", failureEvent.getRoutingKey());
        assertEquals(1, failureEnvelope.path("schemaVersion").asInt());
        assertEquals(repairRequestId.toString(), failureEnvelope.path("correlationId").asText());
        assertEquals(repairRequestId.toString(), failureData.path("repairRequestId").asText());
        assertEquals(persistedTask.getId().toString(), failureData.path("aiTaskId").asText());
        assertEquals("AI_PROVIDER_ERROR", failureData.path("failureCode").asText());
        assertEquals("PROVIDER_CALL", failureData.path("failureStage").asText());
        assertEquals(3, failureData.path("attemptCount").asInt());
        assertEquals(3, failureData.path("maxAttempts").asInt());
        assertTrue(failureData.path("terminal").asBoolean());
        assertEquals(
                persistedTask.getFailedAt().toString(),
                failureData.path("retryExhaustedAt").asText());

        verify(structuredOutputService, times(1)).generate(
                anyString(),
                anyString(),
                eq(RepairAssessmentFields.class), any(com.fixforward.ai.dto.AiUsageContext.class));
    }

    @Test
    void dueRetryReusesSameTaskCompletesAndReturnsPersistedAssessment() {
        repairRequestId = UUID.randomUUID();

        Instant past = Instant.now().minusSeconds(600);

        AiTask dueTask = new AiTask(
                repairRequestId,
                AiTaskType.REPAIR_ASSESSMENT);

        dueTask.markProcessing(past);
        dueTask.scheduleRetry(
                past.plusSeconds(30),
                "AI_PROVIDER_ERROR");

        aiTaskRepository.saveAndFlush(dueTask);

        UUID originalTaskId = dueTask.getId();
        assertNotNull(originalTaskId);

        when(structuredOutputService.generate(
                anyString(),
                anyString(),
                eq(RepairAssessmentFields.class), any(com.fixforward.ai.dto.AiUsageContext.class)))
                .thenReturn(validFields());

        RepairAssessmentResponse firstResponse =
                orchestrationService.assess(validRequest());

        assertEquals(originalTaskId, firstResponse.aiTaskId());
        assertEquals(repairRequestId, firstResponse.repairRequestId());

        AiTask completedTask = aiTaskRepository.findById(originalTaskId)
                .orElseThrow();

        assertEquals(AiTaskStatus.COMPLETED, completedTask.getStatus());
        assertEquals(2, completedTask.getAttemptCount());
        assertNotNull(completedTask.getCompletedAt());
        assertNull(completedTask.getNextRetryAt());
        assertNull(completedTask.getLastErrorCode());

        var storedAssessment = repairAssessmentRepository
                .findByAiTask_Id(originalTaskId)
                .orElseThrow();

        List<AiEventOutbox> completionEvents =
                outboxRepository.findByCorrelationId(repairRequestId);

        assertEquals(1, completionEvents.size());

        AiEventOutbox completionEvent = completionEvents.getFirst();
        JsonNode completionEnvelope = completionEvent.getEventPayload();
        JsonNode completionData = completionEnvelope.path("data");

        assertEquals("AIRepairAssessmentCompleted", completionEvent.getEventName());
        assertEquals("AIRepairAssessmentCompleted", completionEnvelope.path("eventName").asText());
        assertEquals("ai.repair-assessment.completed.v1", completionEvent.getRoutingKey());
        assertEquals(1, completionEnvelope.path("schemaVersion").asInt());
        assertEquals(repairRequestId.toString(), completionEnvelope.path("correlationId").asText());
        assertEquals(repairRequestId.toString(), completionData.path("repairRequestId").asText());
        assertEquals(originalTaskId.toString(), completionData.path("aiTaskId").asText());
        assertEquals(storedAssessment.getId().toString(), completionData.path("assessmentId").asText());
        assertTrue(
                completionData.path("assessmentSchemaVersion").isTextual(),
                "Assessment schema version must be represented as a JSON string.");
        assertEquals("2", completionData.path("assessmentSchemaVersion").asText());
        assertTrue(completionData.path("assessment").isObject());
        assertEquals(
                "Washer stops during the wash cycle.",
                completionData.path("assessment").path("faultSummary").asText());

        RepairAssessmentResponse duplicateResponse =
                orchestrationService.assess(validRequest());

        assertEquals(originalTaskId, duplicateResponse.aiTaskId());
        assertAssessmentEquivalent(
                firstResponse.assessment(),
                duplicateResponse.assessment());

        assertEquals(
                1,
                outboxRepository.findByCorrelationId(repairRequestId).size(),
                "Returning an existing completed assessment must not duplicate its event.");

        verify(structuredOutputService, times(1)).generate(
                anyString(),
                anyString(),
                eq(RepairAssessmentFields.class), any(com.fixforward.ai.dto.AiUsageContext.class));
    }

    @Test
    void terminalFailureAndOutboxInsertRollBackTogether() {
        repairRequestId = UUID.randomUUID();

        Instant past = Instant.now().minusSeconds(600);

        AiTask task = new AiTask(
                repairRequestId,
                AiTaskType.REPAIR_ASSESSMENT);

        task.markProcessing(past);
        task.scheduleRetry(past.plusSeconds(1), "AI_PROVIDER_ERROR");
        task.markProcessing(past.plusSeconds(2));
        task.scheduleRetry(past.plusSeconds(3), "AI_PROVIDER_ERROR");
        task.markProcessing(past.plusSeconds(4));

        aiTaskRepository.saveAndFlush(task);

        UUID taskId = task.getId();
        assertNotNull(taskId);

        doThrow(new DataIntegrityViolationException(
                "Simulated outbox persistence failure."))
                .when(outboxRepository)
                .saveAndFlush(any(AiEventOutbox.class));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> lifecycleService.recordFailure(
                        taskId,
                        "AI_PROVIDER_ERROR",
                        com.fixforward.ai.domain.enums.AiAssessmentFailureStage.PROVIDER_CALL));

        AiTask persistedTask = aiTaskRepository.findById(taskId)
                .orElseThrow();

        assertEquals(
                AiTaskStatus.PROCESSING,
                persistedTask.getStatus(),
                "Terminal FAILED transition must roll back when the outbox insert fails.");

        assertEquals(3, persistedTask.getAttemptCount());
        assertNull(persistedTask.getFailedAt());

        assertTrue(
                outboxRepository.findByCorrelationId(repairRequestId).isEmpty(),
                "A failed outbox insert must not leave a failure event.");
    }

    @Test
    void completionAssessmentAndOutboxInsertRollBackTogether() {
        repairRequestId = UUID.randomUUID();

        AiTask task = new AiTask(
                repairRequestId,
                AiTaskType.REPAIR_ASSESSMENT);

        task.markProcessing(Instant.now().minusSeconds(30));
        aiTaskRepository.saveAndFlush(task);

        UUID taskId = task.getId();
        assertNotNull(taskId);

        RepairAssessmentFields fields = validFields();

        RepairAssessmentResponse response = new RepairAssessmentResponse(
                taskId,
                repairRequestId,
                "1",
                Instant.now(),
                fields);

        JsonNode assessmentPayload = objectMapper.valueToTree(fields);

        doThrow(new DataIntegrityViolationException(
                "Simulated outbox persistence failure."))
                .when(outboxRepository)
                .saveAndFlush(any(AiEventOutbox.class));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> lifecycleService.completeAttempt(
                        response,
                        assessmentPayload));

        AiTask persistedTask = aiTaskRepository.findById(taskId)
                .orElseThrow();

        assertEquals(
                AiTaskStatus.PROCESSING,
                persistedTask.getStatus(),
                "COMPLETED transition must roll back when the outbox insert fails.");

        assertEquals(1, persistedTask.getAttemptCount());

        assertTrue(
                repairAssessmentRepository.findByAiTask_Id(taskId).isEmpty(),
                "The assessment insert must roll back with the completion transaction.");

        assertTrue(
                outboxRepository.findByCorrelationId(repairRequestId).isEmpty(),
                "A failed outbox insert must not leave a completion event.");
    }

    private static void assertAssessmentEquivalent(
            RepairAssessmentFields expected,
            RepairAssessmentFields actual) {

        assertEquals(expected.faultSummary(), actual.faultSummary());
        assertEquals(expected.urgency(), actual.urgency());
        assertEquals(expected.troubleshootingGuidance(), actual.troubleshootingGuidance());
        assertEquals(expected.missingInformation(), actual.missingInformation());
        assertEquals(expected.followUpQuestions(), actual.followUpQuestions());
        assertEquals(expected.recommendedNextSteps(), actual.recommendedNextSteps());
        assertEquals(expected.safetyWarnings(), actual.safetyWarnings());
        assertEquals(expected.uncertaintyNotes(), actual.uncertaintyNotes());

        assertEquals(
                0,
                expected.confidence().compareTo(actual.confidence()),
                "Overall confidence values must be numerically equivalent.");

        assertEquals(
                expected.possibleCauses().size(),
                actual.possibleCauses().size());

        for (int index = 0; index < expected.possibleCauses().size(); index++) {
            PossibleCause expectedCause = expected.possibleCauses().get(index);
            PossibleCause actualCause = actual.possibleCauses().get(index);

            assertEquals(expectedCause.cause(), actualCause.cause());
            assertEquals(expectedCause.reasoning(), actualCause.reasoning());

            assertEquals(
                    0,
                    expectedCause.confidence().compareTo(actualCause.confidence()),
                    "Possible-cause confidence values must be numerically equivalent.");
        }
    }
    private RepairAssessmentFields validFields() {
        return new RepairAssessmentFields(
                "Washer stops during the wash cycle.",
                List.of(new PossibleCause(
                        "Possible drainage obstruction",
                        "The reported stopping behaviour may be consistent with a drainage issue.",
                        new BigDecimal("0.65"))),
                "MODERATE",
                List.of("Stop the cycle and check the user-accessible filter instructions."),
                List.of("The displayed error code is not yet known."),
                List.of("Does the washer display an error code?"),
                List.of("Arrange qualified inspection if the issue continues."),
                List.of("Do not open the appliance or work on internal electrical components."),
                new BigDecimal("0.70"),
                "Possible causes are advisory and are not confirmed diagnoses.",
                "APPLIANCE_DIAGNOSTICS",
                List.of("appliance diagnostics"));
    }
    private AiTask findTask() {
        return aiTaskRepository.findByRepairRequestIdAndTaskType(
                repairRequestId,
                AiTaskType.REPAIR_ASSESSMENT).orElseThrow();
    }

    private RepairAssessmentRequest validRequest() {
        return new RepairAssessmentRequest(
                repairRequestId,
                "The washer stops during the wash cycle.",
                "Washing Machine",
                "Example Brand",
                "Example Model",
                List.of("Stops during washing"),
                List.of("Restarted the appliance"));
    }
}