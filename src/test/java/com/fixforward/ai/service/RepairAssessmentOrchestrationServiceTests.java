package com.fixforward.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.ai.domain.entity.AiTask;
import com.fixforward.ai.domain.entity.RepairAssessment;
import com.fixforward.ai.domain.enums.AiTaskStatus;
import com.fixforward.ai.domain.enums.AiTaskType;
import com.fixforward.ai.dto.PossibleCause;
import com.fixforward.ai.dto.RepairAssessmentFields;
import com.fixforward.ai.dto.RepairAssessmentRequest;
import com.fixforward.ai.dto.RepairAssessmentResponse;
import com.fixforward.ai.prompt.RepairAssessmentPromptService;
import com.fixforward.ai.repository.AiTaskRepository;
import com.fixforward.ai.repository.RepairAssessmentRepository;
import com.fixforward.ai.structured.StructuredOutputService;
import com.fixforward.ai.validation.RepairAssessmentResponseValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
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
    private AiTaskRepository aiTaskRepository;
    private RepairAssessmentRepository repairAssessmentRepository;
    private ObjectMapper objectMapper;
    private RepairAssessmentOrchestrationService service;

    @BeforeEach
    void setUp() {
        promptService = mock(RepairAssessmentPromptService.class);
        structuredOutputService = mock(StructuredOutputService.class);
        responseValidator = mock(RepairAssessmentResponseValidator.class);
        aiTaskRepository = mock(AiTaskRepository.class);
        repairAssessmentRepository = mock(RepairAssessmentRepository.class);
        objectMapper = new ObjectMapper();

        service = new RepairAssessmentOrchestrationService(
                promptService,
                structuredOutputService,
                responseValidator,
                aiTaskRepository,
                repairAssessmentRepository,
                objectMapper);

        when(aiTaskRepository.findByRepairRequestIdAndTaskType(
                REPAIR_REQUEST_ID,
                AiTaskType.REPAIR_ASSESSMENT))
                .thenReturn(Optional.empty());

        when(aiTaskRepository.save(any(AiTask.class))).thenAnswer(invocation -> {
            AiTask task = invocation.getArgument(0);
            assignTaskId(task, AI_TASK_ID);
            return task;
        });

        when(promptService.renderSystemPrompt()).thenReturn("system prompt");
        when(promptService.buildUserPrompt(any(RepairAssessmentRequest.class)))
                .thenReturn("user prompt");
    }

    @Test
    void generatesPersistsAndCompletesRepairAssessment() {
        RepairAssessmentFields fields = validFields();

        when(structuredOutputService.generate(
                anyString(),
                anyString(),
                eq(RepairAssessmentFields.class)))
                .thenReturn(fields);

        RepairAssessmentRequest request = validRequest();

        RepairAssessmentResponse response = service.assess(request);

        assertNotNull(response);
        assertEquals(AI_TASK_ID, response.aiTaskId());
        assertEquals(REPAIR_REQUEST_ID, response.repairRequestId());
        assertEquals("1", response.schemaVersion());
        assertEquals(fields, response.assessment());

        ArgumentCaptor<RepairAssessment> assessmentCaptor =
                ArgumentCaptor.forClass(RepairAssessment.class);

        verify(repairAssessmentRepository).save(assessmentCaptor.capture());

        RepairAssessment stored = assessmentCaptor.getValue();

        assertEquals("1", stored.getSchemaVersion());
        assertEquals(AI_TASK_ID, stored.getAiTask().getId());
        assertEquals(
                "Washer stops during the wash cycle.",
                stored.getAssessmentPayload()
                        .get("faultSummary")
                        .asText());

        ArgumentCaptor<AiTask> taskCaptor =
                ArgumentCaptor.forClass(AiTask.class);

        verify(aiTaskRepository, times(2)).save(taskCaptor.capture());

        AiTask finalTask = taskCaptor.getAllValues().get(1);

        assertEquals(AiTaskStatus.COMPLETED, finalTask.getStatus());
        assertEquals(1, finalTask.getAttemptCount());

        verify(structuredOutputService).generate(
                anyString(),
                anyString(),
                eq(RepairAssessmentFields.class));
    }

    @Test
    void rejectsInvalidGeneratedFieldsBeforeAssessmentPersistence() {
        RepairAssessmentFields invalidFields = validFields();

        when(structuredOutputService.generate(
                anyString(),
                anyString(),
                eq(RepairAssessmentFields.class)))
                .thenReturn(invalidFields);

        doThrow(new IllegalArgumentException("Invalid assessment fields"))
                .when(responseValidator)
                .validateFields(invalidFields);

        assertThrows(
                InvalidRepairAssessmentResponseException.class,
                () -> service.assess(validRequest()));

        verify(repairAssessmentRepository, never())
                .save(any(RepairAssessment.class));

        verify(aiTaskRepository, times(1)).save(any(AiTask.class));
    }

    @Test
    void returnsPersistedAssessmentWhenTaskIsAlreadyCompleted() {
        AiTask completedTask = new AiTask(
                REPAIR_REQUEST_ID,
                AiTaskType.REPAIR_ASSESSMENT);

        completedTask.markProcessing(Instant.parse("2026-12-01T10:00:00Z"));
        completedTask.markCompleted(Instant.parse("2026-12-01T10:01:00Z"));
        assignTaskId(completedTask, AI_TASK_ID);

        RepairAssessmentFields fields = validFields();

        RepairAssessment storedAssessment = new RepairAssessment(
                completedTask,
                "1",
                objectMapper.valueToTree(fields),
                Instant.parse("2026-12-01T10:00:30Z"));

        when(aiTaskRepository.findByRepairRequestIdAndTaskType(
                REPAIR_REQUEST_ID,
                AiTaskType.REPAIR_ASSESSMENT))
                .thenReturn(Optional.of(completedTask));

        when(repairAssessmentRepository.findByAiTask_Id(AI_TASK_ID))
                .thenReturn(Optional.of(storedAssessment));

        RepairAssessmentResponse response = service.assess(validRequest());

        assertEquals(AI_TASK_ID, response.aiTaskId());
        assertEquals(REPAIR_REQUEST_ID, response.repairRequestId());
        RepairAssessmentFields persistedFields = response.assessment();

        assertEquals(fields.faultSummary(), persistedFields.faultSummary());
        assertEquals(fields.urgency(), persistedFields.urgency());
        assertEquals(fields.troubleshootingGuidance(), persistedFields.troubleshootingGuidance());
        assertEquals(fields.missingInformation(), persistedFields.missingInformation());
        assertEquals(fields.followUpQuestions(), persistedFields.followUpQuestions());
        assertEquals(fields.recommendedNextSteps(), persistedFields.recommendedNextSteps());
        assertEquals(fields.safetyWarnings(), persistedFields.safetyWarnings());
        assertEquals(fields.uncertaintyNotes(), persistedFields.uncertaintyNotes());

        assertEquals(0, fields.confidence().compareTo(persistedFields.confidence()));

        assertEquals(fields.possibleCauses().size(), persistedFields.possibleCauses().size());
        assertEquals(
                fields.possibleCauses().get(0).cause(),
                persistedFields.possibleCauses().get(0).cause());
        assertEquals(
                fields.possibleCauses().get(0).reasoning(),
                persistedFields.possibleCauses().get(0).reasoning());
        assertEquals(
                0,
                fields.possibleCauses().get(0).confidence()
                        .compareTo(persistedFields.possibleCauses().get(0).confidence()));

        verifyNoInteractions(structuredOutputService);
        verify(repairAssessmentRepository, never())
                .save(any(RepairAssessment.class));
    }

    @Test
    void wrapsProviderFailureWithoutPersistingAssessment() {
        when(structuredOutputService.generate(
                anyString(),
                anyString(),
                eq(RepairAssessmentFields.class)))
                .thenThrow(new IllegalStateException("provider detail"));

        AiProviderException exception = assertThrows(
                AiProviderException.class,
                () -> service.assess(validRequest()));

        assertNotNull(exception.getCause());
        assertEquals(
                "AI provider did not return a usable repair assessment.",
                exception.getMessage());

        verify(repairAssessmentRepository, never())
                .save(any(RepairAssessment.class));

        verify(aiTaskRepository, times(1)).save(any(AiTask.class));
    }

    @Test
    void rejectsTaskAlreadyProcessingWithoutCallingProvider() {
        AiTask processingTask = new AiTask(
                REPAIR_REQUEST_ID,
                AiTaskType.REPAIR_ASSESSMENT);

        processingTask.markProcessing(Instant.parse("2026-12-01T10:00:00Z"));
        assignTaskId(processingTask, AI_TASK_ID);

        when(aiTaskRepository.findByRepairRequestIdAndTaskType(
                REPAIR_REQUEST_ID,
                AiTaskType.REPAIR_ASSESSMENT))
                .thenReturn(Optional.of(processingTask));

        assertThrows(
                IllegalStateException.class,
                () -> service.assess(validRequest()));

        verifyNoInteractions(structuredOutputService);
        verify(aiTaskRepository, never()).save(any(AiTask.class));
        verifyNoInteractions(repairAssessmentRepository);
    }

    @Test
    void rejectsInvalidRequestBeforeRepositoryOrProviderAccess() {
        RepairAssessmentRequest invalidRequest = new RepairAssessmentRequest(
                null,
                "The appliance stopped working.",
                "Washing Machine",
                "Example Brand",
                "Example Model",
                List.of(),
                List.of());

        doThrow(new IllegalArgumentException("Invalid repair request"))
                .when(responseValidator)
                .validateRequest(invalidRequest);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.assess(invalidRequest));

        verifyNoInteractions(aiTaskRepository);
        verifyNoInteractions(repairAssessmentRepository);
        verifyNoInteractions(structuredOutputService);
        verifyNoInteractions(promptService);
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
                "Possible causes are advisory and are not confirmed diagnoses.");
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