package com.fixforward.ai.event;
import com.fixforward.ai.dto.RepairAssessmentRequest;
import com.fixforward.ai.service.RepairAssessmentOrchestrationService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import java.util.List;
/** Starts mandatory assessment after a committed repair request event. */
@Component
public class RepairRequestSubmittedListener {
    private static final int MAX_REPORTED_ISSUE_LENGTH = 4000;
    private final RepairAssessmentOrchestrationService assessmentService;
    public RepairRequestSubmittedListener(RepairAssessmentOrchestrationService assessmentService) {
        this.assessmentService = assessmentService;
    }
    @RabbitListener(queues = "${fixforward.ai.consumer.repair-request-submitted.queue}",
            containerFactory = "rabbitListenerContainerFactory",
            autoStartup = "${fixforward.ai.consumer.listener-auto-startup:true}")
    public void onRepairRequestSubmitted(RepairRequestSubmittedEvent event) {
        validate(event);
        StringBuilder reportedIssue = new StringBuilder(event.faultDetails().faultDescription().trim());
        if (hasText(event.faultDetails().errorCode())) {
            reportedIssue.append("\nError code: ").append(event.faultDetails().errorCode().trim());
        }
        if (hasText(event.faultDetails().additionalInformation())) {
            reportedIssue.append("\nAdditional information: ")
                    .append(event.faultDetails().additionalInformation().trim());
        }
        if (reportedIssue.length() > MAX_REPORTED_ISSUE_LENGTH) {
            throw new IllegalArgumentException("Repair request fault details exceed the AI assessment input limit.");
        }
        // Product category, brand and model are not present in the producer event.
        // Do not infer them from product/customer identifiers.
        RepairAssessmentRequest request = new RepairAssessmentRequest(
                event.repairRequestId(), reportedIssue.toString(), null, null, null, List.of(), List.of());
        // Exceptions intentionally propagate for broker retry and dead-letter handling.
        assessmentService.assess(request);
    }
    private void validate(RepairRequestSubmittedEvent event) {
        if (event == null) throw new IllegalArgumentException("RepairRequestSubmitted payload is required.");
        if (!RepairRequestSubmittedEvent.EVENT_TYPE.equals(event.eventType())) {
            throw new IllegalArgumentException("Unsupported repair request event type.");
        }
        if (event.schemaVersion() != RepairRequestSubmittedEvent.SCHEMA_VERSION) {
            throw new IllegalArgumentException("Unsupported RepairRequestSubmitted schema version.");
        }
        if (event.eventId() == null || event.occurredAt() == null || event.repairRequestId() == null
                || event.customerId() == null || event.productId() == null || !hasText(event.status())
                || event.faultDetails() == null || !hasText(event.faultDetails().faultDescription())) {
            throw new IllegalArgumentException("RepairRequestSubmitted is missing required fields.");
        }
    }
    private boolean hasText(String value) { return value != null && !value.isBlank(); }
}