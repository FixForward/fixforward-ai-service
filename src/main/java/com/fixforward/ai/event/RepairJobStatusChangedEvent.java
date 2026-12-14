package com.fixforward.ai.event;
import java.time.Instant;
import java.util.UUID;
/** Repair-job status event contract published by Booking and Job Service. */
public record RepairJobStatusChangedEvent(UUID eventId, String eventType, int schemaVersion,
        Instant occurredAt, UUID repairJobId, UUID bookingId, UUID customerId,
        UUID providerId, UUID technicianId,
        String previousStatus, String newStatus) {
    public static final String EVENT_TYPE = "RepairJobStatusChanged";
    public static final int LEGACY_SCHEMA_VERSION = 1;
    public static final int SCHEMA_VERSION = 2;
    public static final String ROUTING_KEY = "repair-job.status-changed.v1";
    public void validate() {
        if (!EVENT_TYPE.equals(eventType)
                || (schemaVersion != LEGACY_SCHEMA_VERSION && schemaVersion != SCHEMA_VERSION)
                || eventId == null || occurredAt == null || repairJobId == null
                || bookingId == null || customerId == null
                || previousStatus == null || previousStatus.isBlank()
                || newStatus == null || newStatus.isBlank()) {
            throw new IllegalArgumentException("Invalid RepairJobStatusChanged v1/v2 event.");
        }
    }
}
