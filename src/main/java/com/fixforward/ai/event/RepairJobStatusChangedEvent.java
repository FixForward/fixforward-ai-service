package com.fixforward.ai.event;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;
import java.util.UUID;
/** Exact v1 event contract published by Booking and Job Service. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RepairJobStatusChangedEvent(UUID eventId, String eventType, int schemaVersion,
        Instant occurredAt, UUID repairJobId, UUID bookingId, UUID customerId,
        String previousStatus, String newStatus) {
    public static final String EVENT_TYPE = "RepairJobStatusChanged";
    public static final int SCHEMA_VERSION = 1;
    public static final String ROUTING_KEY = "repair-job.status-changed.v1";
    public void validate() {
        if (!EVENT_TYPE.equals(eventType) || schemaVersion != SCHEMA_VERSION
                || eventId == null || occurredAt == null || repairJobId == null
                || bookingId == null || customerId == null
                || previousStatus == null || previousStatus.isBlank()
                || newStatus == null || newStatus.isBlank()) {
            throw new IllegalArgumentException("Invalid RepairJobStatusChanged v1 event.");
        }
    }
}
