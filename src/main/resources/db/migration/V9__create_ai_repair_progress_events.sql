-- R5.12: durable, idempotent copy of the Booking and Job Service status event stream.
CREATE TABLE ai_repair_progress_events (
    event_id UUID PRIMARY KEY,
    repair_job_id UUID NOT NULL,
    booking_id UUID NOT NULL,
    customer_id UUID NOT NULL,
    previous_status VARCHAR(80) NOT NULL,
    new_status VARCHAR(80) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX ix_ai_repair_progress_customer_job_time
    ON ai_repair_progress_events (customer_id, repair_job_id, occurred_at, event_id);
