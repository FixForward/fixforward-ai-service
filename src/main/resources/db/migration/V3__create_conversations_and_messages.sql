-- R4.11: AI conversation and message persistence.
--
-- owner_user_id is an external Identity Service reference.
-- context_id is an optional external business-resource reference.
-- No cross-service foreign keys are created.
--
-- Message order is defined by sequence_number within each conversation.
-- The unique constraint prevents duplicate sequence numbers.
-- Sequence allocation and concurrent writer coordination belong to
-- the later conversation-writing workflow.

CREATE TABLE conversations (
    id UUID PRIMARY KEY,

    owner_user_id UUID NOT NULL,

    context_type VARCHAR(80),

    context_id UUID,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT ck_conversations_context_pair
        CHECK (
            (context_type IS NULL AND context_id IS NULL)
            OR
            (context_type IS NOT NULL AND context_id IS NOT NULL)
        ),

    CONSTRAINT ck_conversations_context_type
        CHECK (
            context_type IS NULL
            OR length(trim(context_type)) BETWEEN 1 AND 80
        )
);

CREATE INDEX idx_conversations_owner_updated
    ON conversations (owner_user_id, updated_at DESC);


CREATE TABLE conversation_messages (
    id UUID PRIMARY KEY,

    conversation_id UUID NOT NULL,

    sequence_number BIGINT NOT NULL,

    role VARCHAR(16) NOT NULL,

    content TEXT NOT NULL,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_conversation_messages_conversation
        FOREIGN KEY (conversation_id)
        REFERENCES conversations (id)
        ON DELETE CASCADE,

    CONSTRAINT uk_conversation_messages_sequence
        UNIQUE (conversation_id, sequence_number),

    CONSTRAINT ck_conversation_messages_sequence
        CHECK (sequence_number > 0),

    CONSTRAINT ck_conversation_messages_role
        CHECK (role IN ('SYSTEM', 'USER', 'ASSISTANT', 'TOOL')),

    CONSTRAINT ck_conversation_messages_content
        CHECK (length(trim(content)) > 0)
);