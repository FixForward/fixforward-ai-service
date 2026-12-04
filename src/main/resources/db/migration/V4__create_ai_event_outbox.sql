-- R4.15: Transactional outbox for AI assessment terminal events.
--
-- The event record is committed in the same transaction as the
-- corresponding completed assessment or terminal failed task.
--
-- Delivery is at-least-once. A message may be republished if RabbitMQ
-- confirms it but the database acknowledgement is not committed.
-- Consumers must deduplicate using event_id.
--
-- The AI Service owns this outbox table. It does not declare or own
-- the Repair Request Service consumer queue or its dead-letter queue.

CREATE TABLE ai_event_outbox (
    id UUID PRIMARY KEY,

    event_id UUID NOT NULL,

    event_name VARCHAR(100) NOT NULL,

    routing_key VARCHAR(180) NOT NULL,

    schema_version INTEGER NOT NULL,

    producer VARCHAR(100) NOT NULL,

    correlation_id UUID NOT NULL,

    occurred_at TIMESTAMPTZ NOT NULL,

    event_payload JSONB NOT NULL,

    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',

    publish_attempts INTEGER NOT NULL DEFAULT 0,

    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    locked_until TIMESTAMPTZ,

    published_at TIMESTAMPTZ,

    last_error_code VARCHAR(100),

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_ai_event_outbox_event_id
        UNIQUE (event_id),

    CONSTRAINT ck_ai_event_outbox_event_name
        CHECK (
            event_name IN (
                'AIRepairAssessmentCompleted',
                'AIRepairAssessmentFailed'
            )
        ),

    CONSTRAINT ck_ai_event_outbox_schema_version
        CHECK (schema_version > 0),

    CONSTRAINT ck_ai_event_outbox_status
        CHECK (
            status IN ('PENDING', 'PUBLISHING', 'PUBLISHED')
        ),

    CONSTRAINT ck_ai_event_outbox_publish_attempts
        CHECK (publish_attempts >= 0),

    CONSTRAINT ck_ai_event_outbox_payload_object
        CHECK (jsonb_typeof(event_payload) = 'object'),

    CONSTRAINT ck_ai_event_outbox_lock_metadata
        CHECK (
            (status = 'PUBLISHING' AND locked_until IS NOT NULL)
            OR
            (status <> 'PUBLISHING' AND locked_until IS NULL)
        ),

    CONSTRAINT ck_ai_event_outbox_published_metadata
        CHECK (
            (status = 'PUBLISHED' AND published_at IS NOT NULL)
            OR
            (status <> 'PUBLISHED' AND published_at IS NULL)
        ),

    CONSTRAINT ck_ai_event_outbox_event_name_nonblank
        CHECK (length(trim(event_name)) > 0),

    CONSTRAINT ck_ai_event_outbox_routing_key_nonblank
        CHECK (length(trim(routing_key)) > 0),

    CONSTRAINT ck_ai_event_outbox_producer_nonblank
        CHECK (length(trim(producer)) > 0)
);

CREATE INDEX idx_ai_event_outbox_pending_due
    ON ai_event_outbox (next_attempt_at, created_at)
    WHERE status = 'PENDING';

CREATE INDEX idx_ai_event_outbox_expired_lease
    ON ai_event_outbox (locked_until, created_at)
    WHERE status = 'PUBLISHING';

CREATE INDEX idx_ai_event_outbox_correlation
    ON ai_event_outbox (correlation_id, occurred_at);