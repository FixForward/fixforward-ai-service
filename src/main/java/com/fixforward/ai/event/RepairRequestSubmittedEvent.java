package com.fixforward.ai.event;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
/** Version 1 event emitted by Repair Request Service after commit. */
public record RepairRequestSubmittedEvent(UUID eventId, String eventType, int schemaVersion,
        Instant occurredAt, UUID repairRequestId, UUID customerId, UUID productId,
        String status, List<UUID> attachmentDocumentIds, FaultDetails faultDetails) {
    public static final String EVENT_TYPE = "RepairRequestSubmitted";
    public static final int SCHEMA_VERSION = 1;
    public static final String ROUTING_KEY = "repair-request.submitted.v1";
    public RepairRequestSubmittedEvent {
        attachmentDocumentIds = attachmentDocumentIds == null ? List.of() : List.copyOf(attachmentDocumentIds);
    }
    public record FaultDetails(UUID id, String faultDescription, String errorCode, String additionalInformation) {}
}