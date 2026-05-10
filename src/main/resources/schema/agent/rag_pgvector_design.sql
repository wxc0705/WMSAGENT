CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS rag_child_embedding (
    child_chunk_id TEXT PRIMARY KEY,
    document_id BIGINT NOT NULL,
    parent_chunk_id BIGINT NOT NULL,
    parent_chunk_no INT NOT NULL,
    child_chunk_no INT NOT NULL,
    embedding vector(768) NOT NULL,
    embedding_model TEXT NOT NULL,
    content_hash TEXT NOT NULL,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    create_time TIMESTAMP NOT NULL DEFAULT NOW(),
    update_time TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_rag_child_embedding_doc
ON rag_child_embedding (document_id);

CREATE INDEX IF NOT EXISTS idx_rag_child_embedding_hnsw
ON rag_child_embedding
USING hnsw (embedding vector_cosine_ops);
