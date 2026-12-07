-- K5.10: record advisory quotation-analysis model invocations.
ALTER TABLE ai_usage_logs
    DROP CONSTRAINT ck_ai_usage_logs_operation;

ALTER TABLE ai_usage_logs
    ADD CONSTRAINT ck_ai_usage_logs_operation
    CHECK (operation_type IN (
        'REPAIR_ASSESSMENT',
        'INVOICE_EXTRACTION',
        'WARRANTY_EXTRACTION',
        'QUOTATION_ANALYSIS'
    ));
