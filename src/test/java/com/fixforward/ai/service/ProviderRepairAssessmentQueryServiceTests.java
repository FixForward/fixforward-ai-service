package com.fixforward.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.ai.domain.entity.AiTask;
import com.fixforward.ai.domain.entity.RepairAssessment;
import com.fixforward.ai.domain.enums.AiTaskStatus;
import com.fixforward.ai.repository.RepairAssessmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ProviderRepairAssessmentQueryServiceTests {
    private final RepairAssessmentRepository repository = mock(RepairAssessmentRepository.class);
    private final ObjectMapper mapper = new ObjectMapper();
    private final ProviderRepairAssessmentQueryService service =
            new ProviderRepairAssessmentQueryService(repository, mapper);

    @Test
    void returnsValidatedAssessmentOnlyForItsCompletedRepairRequest() throws Exception {
        UUID assessmentId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        RepairAssessment assessment = mock(RepairAssessment.class);
        AiTask task = mock(AiTask.class);
        when(repository.findById(assessmentId)).thenReturn(Optional.of(assessment));
        when(assessment.getId()).thenReturn(assessmentId);
        when(assessment.getAiTask()).thenReturn(task);
        when(task.getRepairRequestId()).thenReturn(requestId);
        when(task.getStatus()).thenReturn(AiTaskStatus.COMPLETED);
        when(assessment.getSchemaVersion()).thenReturn("2");
        when(assessment.getGeneratedAt()).thenReturn(Instant.parse("2026-12-12T10:00:00Z"));
        when(assessment.getAssessmentPayload()).thenReturn(mapper.readTree("""
                {"faultSummary":"Washer drain failure","possibleCauses":[{"cause":"Blocked drain filter","likelihood":"HIGH","explanation":"Debris may block drainage"}],
                 "urgency":"MODERATE","troubleshootingGuidance":["Inspect the drain filter"],
                 "missingInformation":[],"followUpQuestions":[],"recommendedNextSteps":["Inspect the filter"],
                 "safetyWarnings":["Disconnect power before inspection"],"confidence":0.82,
                 "uncertaintyNotes":"On-site inspection is required","faultCategory":"PLUMBING","requiredSkills":["Plumbing"]}
                """));

        var response = service.getProviderSummary(assessmentId, requestId);

        assertThat(response.assessmentId()).isEqualTo(assessmentId);
        assertThat(response.repairRequestId()).isEqualTo(requestId);
        assertThat(response.assessment().faultSummary()).isEqualTo("Washer drain failure");
        assertThat(response.assessment().safetyWarnings()).contains("Disconnect power before inspection");
    }

    @Test
    void doesNotAllowAssessmentToBeReadForAnotherRepairRequest() {
        UUID assessmentId = UUID.randomUUID();
        RepairAssessment assessment = mock(RepairAssessment.class);
        AiTask task = mock(AiTask.class);
        when(repository.findById(assessmentId)).thenReturn(Optional.of(assessment));
        when(assessment.getAiTask()).thenReturn(task);
        when(task.getRepairRequestId()).thenReturn(UUID.randomUUID());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.getProviderSummary(assessmentId, UUID.randomUUID()));

        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void doesNotExposeAssessmentBeforeTaskCompletion() {
        UUID assessmentId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        RepairAssessment assessment = mock(RepairAssessment.class);
        AiTask task = mock(AiTask.class);
        when(repository.findById(assessmentId)).thenReturn(Optional.of(assessment));
        when(assessment.getAiTask()).thenReturn(task);
        when(task.getRepairRequestId()).thenReturn(requestId);
        when(task.getStatus()).thenReturn(AiTaskStatus.PROCESSING);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.getProviderSummary(assessmentId, requestId));

        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }
}
