CREATE TABLE ai_document_extraction_idempotency (
    idempotency_key varchar(64) PRIMARY KEY,
    document_id uuid NOT NULL,
    document_type varchar(32) NOT NULL CHECK (document_type IN ('INVOICE', 'WARRANTY')),
    request_sha256 varchar(64) NOT NULL,
    status varchar(20) NOT NULL CHECK (status IN ('PROCESSING', 'COMPLETED')),
    response_json text,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT ai_document_extraction_idempotency_response_state_ck
        CHECK ((status = 'PROCESSING' AND response_json IS NULL)
            OR (status = 'COMPLETED' AND response_json IS NOT NULL))
);
