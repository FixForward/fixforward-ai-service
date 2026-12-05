-- R4.16: Persist metadata for every AI model invocation.
--
-- Only operational metadata is stored. Prompts, model responses,
-- document text, customer content and provider credentials are excluded.
--
-- ai_task_id is nullable because document extraction is correlated by
-- document_id without creating an AI assessment task.
--
-- Usage records remain available if the associated AI task is deleted.

CREATE TABLE ai_usage_logs (
    id UUID PRIMARY KEY,

    ai_task_id UUID,

    correlation_id UUID NOT NULL,

    operation_type VARCHAR(40) NOT NULL,

    provider VARCHAR(50) NOT NULL,

    model VARCHAR(150) NOT NULL,

    prompt_tokens INTEGER,

    completion_tokens INTEGER,

    total_tokens INTEGER,

    duration_ms BIGINT NOT NULL,

    attempt_number INTEGER NOT NULL,

    status VARCHAR(16) NOT NULL,

    error_code VARCHAR(100),

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_ai_usage_logs_ai_task
        FOREIGN KEY (ai_task_id)
        REFERENCES ai_tasks (id)
        ON DELETE SET NULL,

    CONSTRAINT ck_ai_usage_logs_operation
        CHECK (operation_type IN (
            'REPAIR_ASSESSMENT',
            'INVOICE_EXTRACTION',
            'WARRANTY_EXTRACTION'
        )),

    CONSTRAINT ck_ai_usage_logs_prompt_tokens
        CHECK (prompt_tokens IS NULL OR prompt_tokens >= 0),

    CONSTRAINT ck_ai_usage_logs_completion_tokens
        CHECK (completion_tokens IS NULL OR completion_tokens >= 0),

    CONSTRAINT ck_ai_usage_logs_total_tokens
        CHECK (total_tokens IS NULL OR total_tokens >= 0),

    CONSTRAINT ck_ai_usage_logs_duration
        CHECK (duration_ms >= 0),

    CONSTRAINT ck_ai_usage_logs_attempt
        CHECK (attempt_number >= 1),

    CONSTRAINT ck_ai_usage_logs_status
        CHECK (status IN ('SUCCESS', 'FAILED')),

    CONSTRAINT ck_ai_usage_logs_error_metadata
        CHECK (
            (status = 'SUCCESS' AND error_code IS NULL)
            OR
            (
                status = 'FAILED'
                AND error_code IS NOT NULL
                AND length(trim(error_code)) BETWEEN 1 AND 100
            )
        ),

    CONSTRAINT ck_ai_usage_logs_provider
        CHECK (length(trim(provider)) BETWEEN 1 AND 50),

    CONSTRAINT ck_ai_usage_logs_model
        CHECK (length(trim(model)) BETWEEN 1 AND 150)
);

CREATE INDEX idx_ai_usage_logs_correlation_created
    ON ai_usage_logs (correlation_id, created_at);

CREATE INDEX idx_ai_usage_logs_ai_task_created
    ON ai_usage_logs (ai_task_id, created_at)
    WHERE ai_task_id IS NOT NULL;

CREATE INDEX idx_ai_usage_logs_created
    ON ai_usage_logs (created_at DESC);
