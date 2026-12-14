package com.fixforward.ai.event;
import com.fixforward.ai.service.RepairProgressEventStore;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;
class RepairJobStatusChangedListenerTests {
    @Test void acceptsLegacyV1Event() {
        var store = mock(RepairProgressEventStore.class);
        var listener = new RepairJobStatusChangedListener(store);
        var event = new RepairJobStatusChangedEvent(UUID.randomUUID(), "RepairJobStatusChanged", 1,
                Instant.parse("2026-12-05T12:30:00Z"), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), null, null, "BOOKING_CONFIRMED", "TECHNICIAN_ASSIGNED");
        listener.onRepairJobStatusChanged(event);
        verify(store).record(event);
    }

    @Test void acceptsCurrentBookingV2Event() {
        var store = mock(RepairProgressEventStore.class);
        var listener = new RepairJobStatusChangedListener(store);
        var event = new RepairJobStatusChangedEvent(UUID.randomUUID(), "RepairJobStatusChanged", 2,
                Instant.parse("2026-12-05T12:30:00Z"), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "BOOKING_CONFIRMED", "TECHNICIAN_ASSIGNED");
        listener.onRepairJobStatusChanged(event);
        verify(store).record(event);
    }

    @Test void rejectsUnsupportedEventSchema() {
        var store = mock(RepairProgressEventStore.class);
        var listener = new RepairJobStatusChangedListener(store);
        var event = new RepairJobStatusChangedEvent(UUID.randomUUID(), "RepairJobStatusChanged", 3,
                Instant.now(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), "BOOKING_CONFIRMED", "TECHNICIAN_ASSIGNED");
        assertThrows(IllegalArgumentException.class, () -> listener.onRepairJobStatusChanged(event));
        verifyNoInteractions(store);
    }
}
