package com.fixforward.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.ai.domain.entity.AiTask;
import com.fixforward.ai.domain.enums.AiAssessmentFailureStage;
import com.fixforward.ai.domain.enums.AiTaskStatus;
import com.fixforward.ai.domain.enums.AiTaskType;
import com.fixforward.ai.dto.PossibleCause;
import com.fixforward.ai.dto.RepairAssessmentFields;
import com.fixforward.ai.dto.RepairAssessmentRequest;
import com.fixforward.ai.dto.RepairAssessmentResponse;
import com.fixforward.ai.prompt.RepairAssessmentPromptService;
import com.fixforward.ai.structured.AiProviderCallException;
import com.fixforward.ai.structured.StructuredOutputService;
import com.fixforward.ai.validation.RepairAssessmentResponseValidator;
import org.springframework.dao.DataIntegrityViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RepairAssessmentOrchestrationServiceTests {

    private static final UUID REPAIR_REQUEST_ID =
            UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    private static final UUID AI_TASK_ID =
            UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    private RepairAssessmentPromptService promptService;
    private StructuredOutputService structuredOutputService;
    private RepairAssessmentResponseValidator responseValidator;
    private AssessmentTaskLifecycleService lifecycleService;
    private ObjectMapper objectMapper;
    private RepairAssessmentOrchestrationService service;

    @BeforeEach
    void setUp() {
        promptService = mock(RepairAssessmentPromptService.class);
        structuredOutputService = mock(StructuredOutputService.class);
        responseValidator = mock(RepairAssessmentResponseValidator.class);
        lifecycleService = mock(AssessmentTaskLifecycleService.class);
        objectMapper = new ObjectMapper();

        service = new RepairAssessmentOrchestrationService(
                promptService,
                structuredOutputService,
                responseValidator,
                lifecycleService,
                objectMapper);

        when(promptService.renderSystemPrompt()).thenReturn("system prompt");
        when(promptService.buildUserPrompt(any(RepairAssessmentRequest.class)))
                .thenReturn("user prompt");
        when(structuredOutputService.generate(
                anyString(), anyString(), eq(RepairAssessmentFields.class), any(com.fixforward.ai.dto.AiUsageContext.class)))
                .thenReturn(validFields());
        when(lifecycleService.startAttempt(REPAIR_REQUEST_ID))
                .thenReturn(processingTask());
        when(lifecycleService.completeAttempt(
                any(RepairAssessmentResponse.class), any(JsonNode.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void generatesValidatesAndDelegatesAtomicCompletion() {
        RepairAssessmentFields fields = validFields();
        when(structuredOutputService.generate(
                anyString(), anyString(), eq(RepairAssessmentFields.class), any(com.fixforward.ai.dto.AiUsageContext.class)))
                .thenReturn(fields);

        RepairAssessmentResponse response = service.assess(validRequest());

        assertNotNull(response);
        assertEquals(AI_TASK_ID, response.aiTaskId());
        assertEquals(REPAIR_REQUEST_ID, response.repairRequestId());
        assertEquals("1", response.schemaVersion());
        assertEquals(fields, response.assessment());

        verify(responseValidator).validateFields(fields);
        verify(responseValidator).validateResponse(any(RepairAssessmentResponse.class));
        verify(lifecycleService).completeAttempt(
                any(RepairAssessmentResponse.class), any(JsonNode.class));
        verify(lifecycleService, never()).recordFailure(any(), anyString(), any(AiAssessmentFailureStage.class));
    }

    @Test
    void recoversFromConcurrentInitialTaskInsertConflict() {
        when(lifecycleService.startAttempt(REPAIR_REQUEST_ID))
                .thenThrow(new DataIntegrityViolationException(
                        "Concurrent request created the unique task first."))
                .thenReturn(processingTask());

        RepairAssessmentResponse response = service.assess(validRequest());

        assertNotNull(response);
        assertEquals(AI_TASK_ID, response.aiTaskId());

        verify(lifecycleService, times(2))
                .startAttempt(REPAIR_REQUEST_ID);

        verify(structuredOutputService, times(1)).generate(
                anyString(),
                anyString(),
                eq(RepairAssessmentFields.class), any(com.fixforward.ai.dto.AiUsageContext.class));

        verify(lifecycleService, times(1)).completeAttempt(
                any(RepairAssessmentResponse.class),
                any(JsonNode.class));
    }
    @Test
    void recordsProviderFailureBeforeThrowingSafeException() {
        when(structuredOutputService.generate(
                anyString(), anyString(), eq(RepairAssessmentFields.class), any(com.fixforward.ai.dto.AiUsageContext.class)))
                .thenThrow(new AiProviderCallException(
                        "AI provider call failed.",
                        new IllegalStateException("provider detail must not be persisted")));

        AiProviderException exception = assertThrows(
                AiProviderException.class,
                () -> service.assess(validRequest()));

        assertNotNull(exception.getCause());
        assertEquals(
                "AI provider did not return a usable repair assessment.",
                exception.getMessage());
        verify(lifecycleService).recordFailure(AI_TASK_ID, "AI_PROVIDER_ERROR", AiAssessmentFailureStage.PROVIDER_CALL);
        verify(lifecycleService, never()).completeAttempt(any(), any());
    }

    @Test
    void recordsMalformedStructuredOutputAsInvalidResponseFailure() {
        when(structuredOutputService.generate(
                anyString(),
                anyString(),
                eq(RepairAssessmentFields.class), any(com.fixforward.ai.dto.AiUsageContext.class)))
                .thenThrow(new com.fixforward.ai.structured.InvalidStructuredOutputException(
                        "Structured conversion failed.",
                        new IllegalArgumentException("malformed model response")));

        InvalidRepairAssessmentResponseException exception = assertThrows(
                InvalidRepairAssessmentResponseException.class,
                () -> service.assess(validRequest()));

        assertEquals(
                "AI repair assessment could not be converted into valid structured output.",
                exception.getMessage());

        verify(lifecycleService).recordFailure(
                AI_TASK_ID,
                "INVALID_AI_RESPONSE",
                AiAssessmentFailureStage.STRUCTURED_OUTPUT);

        verify(lifecycleService, never()).completeAttempt(any(), any());
    }
    @Test
    void recordsInvalidGeneratedFieldsBeforeThrowingSafeException() {
        RepairAssessmentFields fields = validFields();
        when(structuredOutputService.generate(
                anyString(), anyString(), eq(RepairAssessmentFields.class), any(com.fixforward.ai.dto.AiUsageContext.class)))
                .thenReturn(fields);
        doThrow(new IllegalArgumentException("invalid model output detail"))
                .when(responseValidator).validateFields(fields);

        InvalidRepairAssessmentResponseException exception = assertThrows(
                InvalidRepairAssessmentResponseException.class,
                () -> service.assess(validRequest()));

        assertEquals(
                "AI repair assessment failed schema or field validation.",
                exception.getMessage());
        verify(lifecycleService).recordFailure(
                AI_TASK_ID,
                "INVALID_AI_RESPONSE",
                AiAssessmentFailureStage.ASSESSMENT_VALIDATION);
        verify(lifecycleService, never()).completeAttempt(any(), any());
    }

    @Test
    void recordsInvalidResponseEnvelopeBeforeThrowingSafeException() {
        doThrow(new IllegalArgumentException("invalid envelope detail"))
                .when(responseValidator)
                .validateResponse(any(RepairAssessmentResponse.class));

        assertThrows(
                InvalidRepairAssessmentResponseException.class,
                () -> service.assess(validRequest()));

        verify(lifecycleService).recordFailure(
                AI_TASK_ID,
                "INVALID_AI_RESPONSE",
                AiAssessmentFailureStage.ASSESSMENT_VALIDATION);
        verify(lifecycleService, never()).completeAttempt(any(), any());
    }

    @Test
    void returnsPersistedAssessmentForCompletedTaskWithoutCallingModel() {
        AiTask completed = new AiTask(
                REPAIR_REQUEST_ID, AiTaskType.REPAIR_ASSESSMENT);
        completed.markProcessing(Instant.parse("2026-12-01T10:00:00Z"));
        completed.markCompleted(Instant.parse("2026-12-01T10:01:00Z"));
        assignTaskId(completed, AI_TASK_ID);

        RepairAssessmentResponse persisted = new RepairAssessmentResponse(
                AI_TASK_ID,
                REPAIR_REQUEST_ID,
                "1",
                Instant.parse("2026-12-01T10:00:30Z"),
                validFields());

        when(lifecycleService.startAttempt(REPAIR_REQUEST_ID)).thenReturn(completed);
        when(lifecycleService.loadCompletedAssessment(AI_TASK_ID)).thenReturn(persisted);

        RepairAssessmentResponse response = service.assess(validRequest());

        assertSame(persisted, response);
        verify(lifecycleService).loadCompletedAssessment(AI_TASK_ID);
        verifyNoInteractions(structuredOutputService);
        verify(lifecycleService, never()).completeAttempt(any(), any());
    }

    @Test
    void rejectsProcessingTaskWithoutCallingModel() {
        when(lifecycleService.startAttempt(REPAIR_REQUEST_ID))
                .thenThrow(new IllegalStateException("Task is already processing."));

        assertThrows(
                IllegalStateException.class,
                () -> service.assess(validRequest()));

        verifyNoInteractions(structuredOutputService);
        verify(lifecycleService, never()).completeAttempt(any(), any());
    }

    @Test
    void rejectsInvalidRequestBeforePromptOrLifecycleAccess() {
        RepairAssessmentRequest invalidRequest = new RepairAssessmentRequest(
                null,
                "The appliance stopped working.",
                "Washing Machine",
                "Example Brand",
                "Example Model",
                List.of(),
                List.of());

        doThrow(new IllegalArgumentException("Invalid repair request"))
                .when(responseValidator).validateRequest(invalidRequest);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.assess(invalidRequest));

        verifyNoInteractions(lifecycleService);
        verifyNoInteractions(promptService);
        verifyNoInteractions(structuredOutputService);
    }

    @Test
    void promptPreparationFailureDoesNotStartTaskAttempt() {
        when(promptService.renderSystemPrompt())
                .thenThrow(new IllegalStateException("prompt resource unavailable"));

        assertThrows(
                IllegalStateException.class,
                () -> service.assess(validRequest()));

        verifyNoInteractions(lifecycleService);
        verifyNoInteractions(structuredOutputService);
    }

    private RepairAssessmentRequest validRequest() {
        return new RepairAssessmentRequest(
                REPAIR_REQUEST_ID,
                "The washer stops during the wash cycle.",
                "Washing Machine",
                "Example Brand",
                "Example Model",
                List.of("Stops during washing"),
                List.of("Restarted the appliance"));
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

    private AiTask processingTask() {
        AiTask task = new AiTask(REPAIR_REQUEST_ID, AiTaskType.REPAIR_ASSESSMENT);
        task.markProcessing(Instant.parse("2026-12-04T04:00:00Z"));
        assignTaskId(task, AI_TASK_ID);
        return task;
    }

    private static void assignTaskId(AiTask task, UUID id) {
        try {
            Field field = AiTask.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(task, id);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("Unable to assign test AI task ID.", exception);
        }
    }
}