-- R4.10: AI task orchestration and validated repair assessment persistence.
--
-- repair_request_id is an external reference only.
-- No foreign key is created into the Repair Request Service database.
--
-- Retries update the same task record. A unique repair-request/task-type
-- constraint protects against duplicate task creation for this operation.
--
-- RabbitMQ event identity and schema metadata are intentionally deferred
-- until joint architecture tasks J2.5-J2.7 are approved.

CREATE TABLE ai_tasks (
    id UUID PRIMARY KEY,

    repair_request_id UUID NOT NULL,

    task_type VARCHAR(40) NOT NULL,

    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',

    attempt_count INTEGER NOT NULL DEFAULT 0,

    last_attempt_at TIMESTAMPTZ,

    next_retry_at TIMESTAMPTZ,

    completed_at TIMESTAMPTZ,

    failed_at TIMESTAMPTZ,

    last_error_code VARCHAR(100),

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_ai_tasks_request_type
        UNIQUE (repair_request_id, task_type),

    CONSTRAINT ck_ai_tasks_task_type
        CHECK (task_type IN ('REPAIR_ASSESSMENT')),

    CONSTRAINT ck_ai_tasks_status
        CHECK (status IN (
            'PENDING',
            'PROCESSING',
            'RETRYING',
            'COMPLETED',
            'FAILED'
        )),

    CONSTRAINT ck_ai_tasks_attempt_count
        CHECK (attempt_count >= 0),

    CONSTRAINT ck_ai_tasks_completed_metadata
        CHECK (
            (status = 'COMPLETED' AND completed_at IS NOT NULL)
            OR
            (status <> 'COMPLETED' AND completed_at IS NULL)
        ),

    CONSTRAINT ck_ai_tasks_failed_metadata
        CHECK (
            (status = 'FAILED' AND failed_at IS NOT NULL)
            OR
            (status <> 'FAILED' AND failed_at IS NULL)
        ),

    CONSTRAINT ck_ai_tasks_retry_metadata
        CHECK (
            (status = 'RETRYING' AND next_retry_at IS NOT NULL)
            OR
            (status <> 'RETRYING' AND next_retry_at IS NULL)
        )
);

CREATE INDEX idx_ai_tasks_status_retry
    ON ai_tasks (status, next_retry_at);


CREATE TABLE repair_assessments (
    id UUID PRIMARY KEY,

    ai_task_id UUID NOT NULL,

    schema_version VARCHAR(32) NOT NULL,

    assessment_payload JSONB NOT NULL,

    generated_at TIMESTAMPTZ NOT NULL,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_repair_assessments_ai_task
        UNIQUE (ai_task_id),

    CONSTRAINT fk_repair_assessments_ai_task
        FOREIGN KEY (ai_task_id)
        REFERENCES ai_tasks (id)
        ON DELETE CASCADE,

    CONSTRAINT ck_repair_assessments_schema_version
        CHECK (length(trim(schema_version)) BETWEEN 1 AND 32),

    CONSTRAINT ck_repair_assessments_payload_object
        CHECK (jsonb_typeof(assessment_payload) = 'object')
);

CREATE INDEX idx_repair_assessments_generated_at
    ON repair_assessments (generated_at);