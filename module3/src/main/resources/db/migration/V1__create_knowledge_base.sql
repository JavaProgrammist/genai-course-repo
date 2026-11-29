-- Knowledge base for the RAG system: documents + chunks with vectors (pgvector) and full-text index.
-- ${embedding_dimensions} is a Flyway placeholder taken from rag.embedding.dimensions (see application.yml).
-- Changing the embedding size later requires a new migration (or recreating the database).

CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE documents
(
    id           TEXT PRIMARY KEY,
    title        TEXT        NOT NULL,
    category     TEXT        NOT NULL,
    owner        TEXT,
    version      TEXT,
    updated      DATE,
    tags         TEXT[]      NOT NULL DEFAULT '{}',
    source_path  TEXT        NOT NULL,
    content_hash TEXT        NOT NULL,
    ingested_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_documents_category ON documents (category);

CREATE TABLE chunks
(
    id              TEXT PRIMARY KEY,
    document_id     TEXT                         NOT NULL REFERENCES documents (id) ON DELETE CASCADE,
    ordinal         INTEGER                      NOT NULL,
    heading_path    TEXT                         NOT NULL,
    content         TEXT                         NOT NULL,
    content_hash    TEXT                         NOT NULL,
    embedding       vector(${embedding_dimensions}) NOT NULL,
    embedding_model TEXT                         NOT NULL,
    -- Keyword (lexical) search over the section path and the text; complements vector search.
    fts             TSVECTOR GENERATED ALWAYS AS (
                        to_tsvector('english', heading_path || ' ' || content)
                        ) STORED,
    UNIQUE (document_id, ordinal)
);

CREATE INDEX idx_chunks_embedding ON chunks USING hnsw (embedding vector_cosine_ops);
CREATE INDEX idx_chunks_fts ON chunks USING gin (fts);
