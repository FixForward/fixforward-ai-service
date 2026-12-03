package com.fixforward.ai.service;

import com.fixforward.ai.domain.entity.AiTask;
import com.fixforward.ai.domain.enums.AiTaskStatus;
import com.fixforward.ai.domain.enums.AiTaskType;
import com.fixforward.ai.dto.PossibleCause;
import com.fixforward.ai.dto.RepairAssessmentFields;
import com.fixforward.ai.dto.RepairAssessmentResponse;
import com.fixforward.ai.dto.RepairAssessmentRequest;
import com.fixforward.ai.repository.AiTaskRepository;
import com.fixforward.ai.repository.RepairAssessmentRepository;
import com.fixforward.ai.structured.StructuredOutputService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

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
    private AiTaskRepository aiTaskRepository;

    @Autowired
    private RepairAssessmentRepository repairAssessmentRepository;

    @MockitoBean
    private StructuredOutputService structuredOutputService;

    private UUID repairRequestId;

    @AfterEach
    void cleanUpTestTask() {
        if (repairRequestId == null) {
            return;
        }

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
                eq(RepairAssessmentFields.class)))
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

        assertThrows(
                AssessmentRetryNotDueException.class,
                () -> orchestrationService.assess(validRequest()));

        verify(structuredOutputService, times(1)).generate(
                anyString(),
                anyString(),
                eq(RepairAssessmentFields.class));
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
                eq(RepairAssessmentFields.class)))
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

        verify(structuredOutputService, times(1)).generate(
                anyString(),
                anyString(),
                eq(RepairAssessmentFields.class));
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
                eq(RepairAssessmentFields.class)))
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

        assertTrue(
                repairAssessmentRepository.findByAiTask_Id(originalTaskId).isPresent(),
                "The successful retry must persist its assessment.");

        RepairAssessmentResponse duplicateResponse =
                orchestrationService.assess(validRequest());

        assertEquals(originalTaskId, duplicateResponse.aiTaskId());
        assertAssessmentEquivalent(
                firstResponse.assessment(),
                duplicateResponse.assessment());

        verify(structuredOutputService, times(1)).generate(
                anyString(),
                anyString(),
                eq(RepairAssessmentFields.class));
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
                "Possible causes are advisory and are not confirmed diagnoses.");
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