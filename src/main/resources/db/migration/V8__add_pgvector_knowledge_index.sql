-- R5.3 - PostgreSQL pgvector knowledge index.
-- Embeddings use text-embedding-3-small at 1536 dimensions. Changing model
-- dimensions requires a planned table migration and full re-index.
CREATE EXTENSION IF NOT EXISTS vector;
CREATE EXTENSION IF NOT EXISTS hstore;
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

CREATE TABLE IF NOT EXISTS vector_store (
    id UUID DEFAULT uuid_generate_v4() PRIMARY KEY,
    content TEXT,
    metadata JSON,
    embedding VECTOR(1536)
);

CREATE INDEX IF NOT EXISTS ix_vector_store_embedding_hnsw
    ON vector_store USING HNSW (embedding vector_cosine_ops);

CREATE TABLE ai_knowledge_documents (
    document_id UUID PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    source_type VARCHAR(40) NOT NULL
        CHECK (source_type IN ('TECHNICAL_MANUAL', 'TROUBLESHOOTING_GUIDE', 'SAFETY_BULLETIN')),
    source_reference VARCHAR(500) NOT NULL,
    content_sha256 CHAR(64) NOT NULL,
    chunk_count INTEGER NOT NULL CHECK (chunk_count > 0),
    indexed_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX ix_ai_knowledge_documents_source_type
    ON ai_knowledge_documents (source_type);
