package com.fixforward.ai.event;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class RepairJobStatusChangedRabbitMqTests {

    @Autowired private RabbitTemplate rabbitTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void consumesAndDeduplicatesRealBookingStatusEvents() throws Exception {
        UUID eventId = UUID.randomUUID();
        Map<String, Object> event = Map.ofEntries(
                Map.entry("eventId", eventId.toString()),
                Map.entry("eventType", RepairJobStatusChangedEvent.EVENT_TYPE),
                Map.entry("schemaVersion", RepairJobStatusChangedEvent.SCHEMA_VERSION),
                Map.entry("occurredAt", Instant.now().toString()),
                Map.entry("repairJobId", UUID.randomUUID().toString()),
                Map.entry("bookingId", UUID.randomUUID().toString()),
                Map.entry("customerId", UUID.randomUUID().toString()),
                Map.entry("providerId", UUID.randomUUID().toString()),
                Map.entry("technicianId", UUID.randomUUID().toString()),
                Map.entry("previousStatus", "BOOKING_CONFIRMED"),
                Map.entry("newStatus", "TECHNICIAN_ASSIGNED"));

        rabbitTemplate.convertAndSend(
                "fixforward.events", RepairJobStatusChangedEvent.ROUTING_KEY, event);
        rabbitTemplate.convertAndSend(
                "fixforward.events", RepairJobStatusChangedEvent.ROUTING_KEY, event);

        long deadline = System.nanoTime() + java.time.Duration.ofSeconds(15).toNanos();
        Integer count = 0;
        while (System.nanoTime() < deadline) {
            count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM ai_repair_progress_events WHERE event_id = ?",
                    Integer.class,
                    eventId);
            if (count != null && count == 1) break;
            Thread.sleep(100);
        }

        assertTrue(count != null && count == 1,
                "The real RabbitMQ consumer must persist the event exactly once.");
        jdbcTemplate.update("DELETE FROM ai_repair_progress_events WHERE event_id = ?", eventId);
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ai_repair_progress_events WHERE event_id = ?",
                Integer.class,
                eventId));
    }
}
