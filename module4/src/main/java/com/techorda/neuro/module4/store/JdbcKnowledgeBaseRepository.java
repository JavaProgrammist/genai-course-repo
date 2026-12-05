package com.techorda.neuro.module4.store;

import com.techorda.neuro.module4.ingestion.DocumentChunk;
import com.techorda.neuro.module4.ingestion.SourceDocument;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** PostgreSQL + pgvector implementation. All values are bound as parameters (no string-built SQL). */
@Repository
public class JdbcKnowledgeBaseRepository implements KnowledgeBaseRepository {

    private static final String HIT_COLUMNS = """
            c.id AS chunk_id, c.document_id, d.title AS document_title, d.category, d.version,
            c.heading_path, c.content""";

    private static final String VECTOR_SEARCH = """
            SELECT %s, 1 - (c.embedding <=> CAST(:embedding AS vector)) AS score
            FROM chunks c JOIN documents d ON d.id = c.document_id
            WHERE (CAST(:category AS text) IS NULL OR d.category = :category)
            ORDER BY c.embedding <=> CAST(:embedding AS vector)
            LIMIT :limit""".formatted(HIT_COLUMNS);

    // Keyword search with IDF weighting (the idea of BM25 without term-frequency saturation):
    //  1. the question is normalised exactly like the indexed text (stemming, stop words removed) into lexemes;
    //  2. each lexeme gets weight ln(1 + (N - df + 0.5) / (df + 0.5)), where df is the number of chunks that
    //     contain it, so rare words ("SEV1") count more than common ones ("days", "must");
    //  3. a chunk scores the sum of the weights of the lexemes it contains; any one lexeme is enough to match.
    // Plain ts_rank gives all words the same weight, which let generic words outrank the specific ones.
    // Lexemes are bound through quote_literal/to_tsquery, so user text is never interpreted as query syntax.
    private static final String TEXT_SEARCH = """
            WITH terms AS (
                SELECT DISTINCT lexeme
                FROM unnest(tsvector_to_array(to_tsvector('english', CAST(:query AS text)))) AS lexeme),
            doc_freq AS (
                SELECT t.lexeme,
                       (SELECT count(*) FROM chunks x
                         WHERE x.fts @@ to_tsquery('simple', quote_literal(t.lexeme))) AS df
                FROM terms t),
            weights AS (
                SELECT f.lexeme, ln(1 + (total.n - f.df + 0.5) / (f.df + 0.5)) AS weight
                FROM doc_freq f, (SELECT count(*) AS n FROM chunks) total
                WHERE f.df > 0)
            SELECT %s, sum(w.weight) AS score
            FROM weights w
            JOIN chunks c ON c.fts @@ to_tsquery('simple', quote_literal(w.lexeme))
            JOIN documents d ON d.id = c.document_id
            WHERE (CAST(:category AS text) IS NULL OR d.category = :category)
            GROUP BY c.id, d.id
            ORDER BY score DESC, c.id
            LIMIT :limit""".formatted(HIT_COLUMNS);

    private final JdbcClient jdbc;

    /** @param jdbc Spring's fluent JDBC client; all statements use named parameters */
    public JdbcKnowledgeBaseRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void upsertDocument(SourceDocument document) {
        jdbc.sql("""
                        INSERT INTO documents (id, title, category, owner, version, updated, tags, source_path, content_hash)
                        VALUES (:id, :title, :category, :owner, :version, :updated, :tags, :sourcePath, :contentHash)
                        ON CONFLICT (id) DO UPDATE SET
                            title = EXCLUDED.title, category = EXCLUDED.category, owner = EXCLUDED.owner,
                            version = EXCLUDED.version, updated = EXCLUDED.updated, tags = EXCLUDED.tags,
                            source_path = EXCLUDED.source_path, content_hash = EXCLUDED.content_hash,
                            ingested_at = now()""")
                .param("id", document.id())
                .param("title", document.title())
                .param("category", document.category())
                .param("owner", document.owner())
                .param("version", document.version())
                .param("updated", document.updated() == null ? null : Date.valueOf(document.updated()))
                .param("tags", document.tags().toArray(String[]::new))
                .param("sourcePath", document.sourcePath())
                .param("contentHash", document.contentHash())
                .update();
    }

    @Override
    public Map<String, StoredChunkInfo> findChunks(String documentId) {
        record Row(String id, StoredChunkInfo info) {
        }
        Map<String, StoredChunkInfo> result = new LinkedHashMap<>();
        jdbc.sql("SELECT id, content_hash, embedding_model FROM chunks WHERE document_id = :documentId")
                .param("documentId", documentId)
                .query((rs, rowNum) -> new Row(rs.getString("id"),
                        new StoredChunkInfo(rs.getString("content_hash"), rs.getString("embedding_model"))))
                .list()
                .forEach(row -> result.put(row.id(), row.info()));
        return result;
    }

    @Override
    public void upsertChunk(DocumentChunk chunk, float[] embedding, String embeddingModel) {
        jdbc.sql("""
                        INSERT INTO chunks (id, document_id, ordinal, heading_path, content, content_hash,
                                            embedding, embedding_model)
                        VALUES (:id, :documentId, :ordinal, :headingPath, :content, :contentHash,
                                CAST(:embedding AS vector), :embeddingModel)
                        ON CONFLICT (id) DO UPDATE SET
                            heading_path = EXCLUDED.heading_path, content = EXCLUDED.content,
                            content_hash = EXCLUDED.content_hash, embedding = EXCLUDED.embedding,
                            embedding_model = EXCLUDED.embedding_model""")
                .param("id", chunk.id())
                .param("documentId", chunk.documentId())
                .param("ordinal", chunk.ordinal())
                .param("headingPath", chunk.headingPath())
                .param("content", chunk.content())
                .param("contentHash", chunk.contentHash())
                .param("embedding", toVectorLiteral(embedding))
                .param("embeddingModel", embeddingModel)
                .update();
    }

    @Override
    public void deleteChunksExcept(String documentId, Collection<String> keepChunkIds) {
        // keepChunkIds is never empty for a document with content; an empty list would delete every chunk.
        jdbc.sql("DELETE FROM chunks WHERE document_id = :documentId AND NOT (id = ANY (:keep))")
                .param("documentId", documentId)
                .param("keep", keepChunkIds.toArray(String[]::new))
                .update();
    }

    @Override
    public int deleteDocumentsExcept(Collection<String> keepDocumentIds) {
        return jdbc.sql("DELETE FROM documents WHERE NOT (id = ANY (:keep))")
                .param("keep", keepDocumentIds.toArray(String[]::new))
                .update();
    }

    @Override
    public List<ChunkHit> searchByVector(float[] queryEmbedding, String category, int limit) {
        return jdbc.sql(VECTOR_SEARCH)
                .param("embedding", toVectorLiteral(queryEmbedding))
                .param("category", category)
                .param("limit", limit)
                .query(JdbcKnowledgeBaseRepository::mapHit)
                .list();
    }

    @Override
    public List<ChunkHit> searchByText(String query, String category, int limit) {
        return jdbc.sql(TEXT_SEARCH)
                .param("query", query)
                .param("category", category)
                .param("limit", limit)
                .query(JdbcKnowledgeBaseRepository::mapHit)
                .list();
    }

    @Override
    public List<String> findCategories() {
        return jdbc.sql("SELECT DISTINCT category FROM documents ORDER BY category")
                .query(String.class)
                .list();
    }

    @Override
    public long countDocuments() {
        return jdbc.sql("SELECT count(*) FROM documents").query(Long.class).single();
    }

    @Override
    public long countChunks() {
        return jdbc.sql("SELECT count(*) FROM chunks").query(Long.class).single();
    }

    @Override
    public List<String> findAllChunkContents() {
        return jdbc.sql("SELECT content FROM chunks ORDER BY id").query(String.class).list();
    }

    /** Maps one result row of the vector or keyword search to a {@link ChunkHit}. */
    private static ChunkHit mapHit(ResultSet rs, int rowNum) throws SQLException {
        return new ChunkHit(
                rs.getString("chunk_id"),
                rs.getString("document_id"),
                rs.getString("document_title"),
                rs.getString("category"),
                rs.getString("version"),
                rs.getString("heading_path"),
                rs.getString("content"),
                rs.getDouble("score"));
    }

    /**
     * Converts a vector to the pgvector text format {@code [0.1,0.2,...]}; the SQL then casts it with
     * {@code CAST(:embedding AS vector)}, so the vector is still passed as a bound parameter.
     */
    static String toVectorLiteral(float[] vector) {
        StringBuilder literal = new StringBuilder(vector.length * 8).append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                literal.append(',');
            }
            literal.append(vector[i]);
        }
        return literal.append(']').toString();
    }
}
