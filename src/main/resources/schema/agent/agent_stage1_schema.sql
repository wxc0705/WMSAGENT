-- Agent stage 1 schema.
-- Run this in the current MySQL business database.

CREATE TABLE IF NOT EXISTS agent_conversation (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    title VARCHAR(120) NOT NULL,
    summary TEXT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_agent_conversation_user_time (user_id, update_time)
);

CREATE TABLE IF NOT EXISTS agent_message (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    conversation_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    role VARCHAR(20) NOT NULL,
    message_type VARCHAR(30) NOT NULL,
    content LONGTEXT NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_agent_message_conversation_time (conversation_id, create_time),
    CONSTRAINT fk_agent_message_conversation
        FOREIGN KEY (conversation_id) REFERENCES agent_conversation (id)
        ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS agent_entity_memory (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    conversation_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    entity_type VARCHAR(40) NOT NULL,
    entity_key VARCHAR(160) NOT NULL,
    entity_name VARCHAR(255) NOT NULL,
    source_intent VARCHAR(80) NULL,
    metadata_json LONGTEXT NULL,
    last_mention_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_agent_entity_memory_entity (conversation_id, entity_type, entity_key),
    INDEX idx_agent_entity_memory_recent (conversation_id, last_mention_time),
    INDEX idx_agent_entity_memory_user_recent (user_id, last_mention_time),
    CONSTRAINT fk_agent_entity_memory_conversation
        FOREIGN KEY (conversation_id) REFERENCES agent_conversation (id)
        ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS agent_trace (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    conversation_id BIGINT NULL,
    user_id BIGINT NULL,
    role VARCHAR(80) NULL,
    original_question LONGTEXT NOT NULL,
    corrected_question LONGTEXT NULL,
    route VARCHAR(40) NULL,
    intent VARCHAR(60) NULL,
    answer LONGTEXT NULL,
    success TINYINT(1) NOT NULL DEFAULT 0,
    error_message TEXT NULL,
    model_name VARCHAR(120) NULL,
    start_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    end_time DATETIME NULL,
    duration_ms BIGINT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_agent_trace_user_time (user_id, create_time),
    INDEX idx_agent_trace_conversation (conversation_id),
    INDEX idx_agent_trace_route_time (route, create_time),
    INDEX idx_agent_trace_success_time (success, create_time)
);

CREATE TABLE IF NOT EXISTS agent_trace_step (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    trace_id BIGINT NOT NULL,
    step_no INT NOT NULL,
    step_type VARCHAR(60) NOT NULL,
    thought LONGTEXT NULL,
    action_type VARCHAR(40) NULL,
    action_name VARCHAR(120) NULL,
    action_arguments LONGTEXT NULL,
    observation LONGTEXT NULL,
    sql_text LONGTEXT NULL,
    data_json LONGTEXT NULL,
    row_count INT NULL,
    success TINYINT(1) NOT NULL DEFAULT 1,
    error_message TEXT NULL,
    duration_ms BIGINT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_agent_trace_step_trace (trace_id, step_no),
    CONSTRAINT fk_agent_trace_step_trace
        FOREIGN KEY (trace_id) REFERENCES agent_trace (id)
        ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS rag_document (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    file_name VARCHAR(255) NOT NULL,
    file_type VARCHAR(40) NOT NULL,
    file_size BIGINT NOT NULL DEFAULT 0,
    sha256 CHAR(64) NOT NULL,
    status VARCHAR(30) NOT NULL,
    error_message TEXT NULL,
    parent_chunk_count INT NOT NULL DEFAULT 0,
    child_chunk_count INT NOT NULL DEFAULT 0,
    create_user BIGINT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_rag_document_sha256 (sha256)
);

CREATE TABLE IF NOT EXISTS rag_parent_chunk (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    document_id BIGINT NOT NULL,
    chunk_no INT NOT NULL,
    title VARCHAR(255) NULL,
    content LONGTEXT NOT NULL,
    token_estimate INT NOT NULL DEFAULT 0,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_rag_parent_chunk_no (document_id, chunk_no),
    INDEX idx_rag_parent_document (document_id),
    CONSTRAINT fk_rag_parent_document
        FOREIGN KEY (document_id) REFERENCES rag_document (id)
        ON DELETE CASCADE
);

-- Run this in PostgreSQL, in the PGvector database configured by agent.pgvector.jdbc-url.
-- CREATE EXTENSION IF NOT EXISTS vector;
-- CREATE TABLE IF NOT EXISTS rag_child_embedding (
--     child_chunk_id TEXT PRIMARY KEY,
--     document_id BIGINT NOT NULL,
--     parent_chunk_id BIGINT NOT NULL,
--     parent_chunk_no INT NOT NULL,
--     child_chunk_no INT NOT NULL,
--     embedding vector(768) NOT NULL,
--     embedding_model TEXT NOT NULL,
--     content_hash TEXT NOT NULL,
--     metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
--     create_time TIMESTAMP NOT NULL DEFAULT NOW(),
--     update_time TIMESTAMP NOT NULL DEFAULT NOW()
-- );
-- CREATE INDEX IF NOT EXISTS idx_rag_child_embedding_doc ON rag_child_embedding (document_id);
-- CREATE INDEX IF NOT EXISTS idx_rag_child_embedding_hnsw
--     ON rag_child_embedding USING hnsw (embedding vector_cosine_ops);

-- Elasticsearch index suggestion:
-- index name: wms_rag_chunks
-- fields: childChunkId(keyword), documentId(long), parentChunkId(long),
-- fileName(keyword/text), title(text), text(text),
-- parentChunkNo(integer), childChunkNo(integer), metadata(object)
