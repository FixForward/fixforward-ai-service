-- R4.15: Fencing token for outbox publication leases.
--
-- A new unique token is assigned to every claim. A publisher may only
-- acknowledge or reschedule the exact claim it received.
--
-- Existing PUBLISHING rows are returned to PENDING during this migration.
-- No R4.15 publisher has been deployed yet.

ALTER TABLE ai_event_outbox
    ADD COLUMN lease_token UUID;

UPDATE ai_event_outbox
SET
    status = 'PENDING',
    locked_until = NULL,
    lease_token = NULL
WHERE status = 'PUBLISHING';

ALTER TABLE ai_event_outbox
    ADD CONSTRAINT ck_ai_event_outbox_lease_token
    CHECK (
        (status = 'PUBLISHING' AND lease_token IS NOT NULL)
        OR
        (status <> 'PUBLISHING' AND lease_token IS NULL)
    );