package com.fixforward.ai.event;
import com.fixforward.ai.dto.RepairAssessmentRequest;
import com.fixforward.ai.service.RepairAssessmentOrchestrationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
@ExtendWith(MockitoExtension.class)
class RepairRequestSubmittedListenerTests {
    @Mock RepairAssessmentOrchestrationService assessmentService;
    @InjectMocks RepairRequestSubmittedListener listener;
    @Test void mapsCommittedFaultDetailsIntoAssessmentRequest() {
        UUID requestId = UUID.randomUUID();
        var event = new RepairRequestSubmittedEvent(UUID.randomUUID(), "RepairRequestSubmitted", 1,
                Instant.parse("2026-12-08T10:00:00Z"), requestId, UUID.randomUUID(), UUID.randomUUID(),
                "SUBMITTED", List.of(), new RepairRequestSubmittedEvent.FaultDetails(
                UUID.randomUUID(), "Washer does not drain", "E21", "Humming sound"));
        listener.onRepairRequestSubmitted(event);
        ArgumentCaptor<RepairAssessmentRequest> captor = ArgumentCaptor.forClass(RepairAssessmentRequest.class);
        verify(assessmentService).assess(captor.capture());
        assertEquals(requestId, captor.getValue().repairRequestId());
        assertEquals("Washer does not drain\nError code: E21\nAdditional information: Humming sound",
                captor.getValue().reportedIssue());
        assertEquals(null, captor.getValue().productCategory());
    }
    @Test void rejectsUnknownEventType() {
        var event = new RepairRequestSubmittedEvent(UUID.randomUUID(), "Unknown", 1, Instant.now(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "SUBMITTED", List.of(),
                new RepairRequestSubmittedEvent.FaultDetails(UUID.randomUUID(), "Fault", null, null));
        assertThrows(IllegalArgumentException.class, () -> listener.onRepairRequestSubmitted(event));
        verifyNoInteractions(assessmentService);
    }
    @Test void rejectsUnsupportedSchemaVersion() {
        var event = new RepairRequestSubmittedEvent(UUID.randomUUID(), "RepairRequestSubmitted", 2,
                Instant.now(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "SUBMITTED", List.of(),
                new RepairRequestSubmittedEvent.FaultDetails(UUID.randomUUID(), "Fault", null, null));
        assertThrows(IllegalArgumentException.class, () -> listener.onRepairRequestSubmitted(event));
        verifyNoInteractions(assessmentService);
    }
    @Test void rejectsMissingFaultDetails() {
        var event = new RepairRequestSubmittedEvent(UUID.randomUUID(), "RepairRequestSubmitted", 1,
                Instant.now(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "SUBMITTED", List.of(), null);
        assertThrows(IllegalArgumentException.class, () -> listener.onRepairRequestSubmitted(event));
        verifyNoInteractions(assessmentService);
    }
}