package com.techorda.neuro.module4.store;

import com.techorda.neuro.module4.ingestion.DocumentChunk;
import com.techorda.neuro.module4.ingestion.SourceDocument;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Storage and search of documents and chunk vectors. */
public interface KnowledgeBaseRepository {

    /** Inserts the document or updates its metadata if the id already exists. */
    void upsertDocument(SourceDocument document);

    /** Chunk id to stored info, for one document. */
    Map<String, StoredChunkInfo> findChunks(String documentId);

    /** Inserts the chunk with its vector, or replaces text, vector and model if the chunk id already exists. */
    void upsertChunk(DocumentChunk chunk, float[] embedding, String embeddingModel);

    /** Removes chunks of the document that are not in {@code keepChunkIds}. */
    void deleteChunksExcept(String documentId, Collection<String> keepChunkIds);

    /** Removes documents (and their chunks) that are not in {@code keepDocumentIds}; returns how many. */
    int deleteDocumentsExcept(Collection<String> keepDocumentIds);

    /** Nearest chunks by cosine similarity; {@code category} may be null (no filter). */
    List<ChunkHit> searchByVector(float[] queryEmbedding, String category, int limit);

    /** Chunks matching any word of the query (full-text search); {@code category} may be null. */
    List<ChunkHit> searchByText(String query, String category, int limit);

    /** Distinct document categories, sorted; used by the UI filter. */
    List<String> findCategories();

    /** Number of indexed documents. */
    long countDocuments();

    /** Number of indexed chunks. */
    long countChunks();

    /** Text of every indexed chunk; used to verify that benchmark evidence exists in the index. */
    List<String> findAllChunkContents();
}
