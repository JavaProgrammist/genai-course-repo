package com.techorda.neuro.module4.support;

import com.techorda.neuro.module4.ingestion.DocumentChunk;
import com.techorda.neuro.module4.ingestion.SourceDocument;
import com.techorda.neuro.module4.store.ChunkHit;
import com.techorda.neuro.module4.store.KnowledgeBaseRepository;
import com.techorda.neuro.module4.store.StoredChunkInfo;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Storage fake for ingestion tests (no search support). */
public class InMemoryKnowledgeBase implements KnowledgeBaseRepository {

    private final Map<String, SourceDocument> documents = new HashMap<>();
    private final Map<String, DocumentChunk> chunks = new HashMap<>();
    private final Map<String, StoredChunkInfo> info = new HashMap<>();

    @Override
    public void upsertDocument(SourceDocument document) {
        documents.put(document.id(), document);
    }

    @Override
    public Map<String, StoredChunkInfo> findChunks(String documentId) {
        Map<String, StoredChunkInfo> result = new HashMap<>();
        chunks.values().stream().filter(chunk -> chunk.documentId().equals(documentId))
                .forEach(chunk -> result.put(chunk.id(), info.get(chunk.id())));
        return result;
    }

    @Override
    public void upsertChunk(DocumentChunk chunk, float[] embedding, String embeddingModel) {
        chunks.put(chunk.id(), chunk);
        info.put(chunk.id(), new StoredChunkInfo(chunk.contentHash(), embeddingModel));
    }

    @Override
    public void deleteChunksExcept(String documentId, Collection<String> keepChunkIds) {
        Set<String> keep = new HashSet<>(keepChunkIds);
        chunks.values().removeIf(chunk -> chunk.documentId().equals(documentId) && !keep.contains(chunk.id()));
        info.keySet().removeIf(id -> !chunks.containsKey(id));
    }

    @Override
    public int deleteDocumentsExcept(Collection<String> keepDocumentIds) {
        Set<String> keep = new HashSet<>(keepDocumentIds);
        Set<String> removed = new HashSet<>(documents.keySet());
        removed.removeAll(keep);
        removed.forEach(documents::remove);
        chunks.values().removeIf(chunk -> removed.contains(chunk.documentId()));
        info.keySet().removeIf(id -> !chunks.containsKey(id));
        return removed.size();
    }

    @Override
    public List<ChunkHit> searchByVector(float[] queryEmbedding, String category, int limit) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ChunkHit> searchByText(String query, String category, int limit) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<String> findCategories() {
        return documents.values().stream().map(SourceDocument::category).distinct().sorted().toList();
    }

    @Override
    public long countDocuments() {
        return documents.size();
    }

    @Override
    public long countChunks() {
        return chunks.size();
    }

    @Override
    public List<String> findAllChunkContents() {
        return chunks.values().stream().map(DocumentChunk::content).toList();
    }
}
