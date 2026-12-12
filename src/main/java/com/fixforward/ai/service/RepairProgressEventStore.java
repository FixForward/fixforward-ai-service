package com.fixforward.ai.service;
import com.fixforward.ai.event.RepairJobStatusChangedEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.sql.Timestamp;
@Repository
public class RepairProgressEventStore {
    private final JdbcTemplate jdbcTemplate;
    public RepairProgressEventStore(JdbcTemplate jdbcTemplate) { this.jdbcTemplate = jdbcTemplate; }
    /** eventId is the idempotency key for at-least-once RabbitMQ delivery. */
    @Transactional
    public void record(RepairJobStatusChangedEvent event) {
        event.validate();
        jdbcTemplate.update("""
                INSERT INTO ai_repair_progress_events
                    (event_id, repair_job_id, booking_id, customer_id,
                     previous_status, new_status, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (event_id) DO NOTHING
                """, event.eventId(), event.repairJobId(), event.bookingId(), event.customerId(),
                event.previousStatus(), event.newStatus(), Timestamp.from(event.occurredAt()));
    }
}
