package com.techorda.neuro.module4.retrieval;

import com.techorda.neuro.module4.config.RagProperties;
import com.techorda.neuro.module4.embedding.EmbeddingClient;
import com.techorda.neuro.module4.store.ChunkHit;
import com.techorda.neuro.module4.store.KnowledgeBaseRepository;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Hybrid search: the query is converted to an embedding for vector search, and the same text is used for
 * keyword search; both result lists are merged with {@link RankFusion}. Keyword search compensates for
 * embeddings missing exact terms (identifiers, numbers, acronyms).
 */
@Component
public class HybridChunkRetriever implements ChunkRetriever {

    private final EmbeddingClient embeddingClient;
    private final KnowledgeBaseRepository repository;
    private final RagProperties.Retrieval settings;

    /** @param properties source of the candidate count and the RRF constant */
    public HybridChunkRetriever(EmbeddingClient embeddingClient, KnowledgeBaseRepository repository,
                           RagProperties properties) {
        this.embeddingClient = embeddingClient;
        this.repository = repository;
        this.settings = properties.retrieval();
    }

    /**
     * Embeds the query, runs the vector search and the keyword search (each returns at least
     * {@code candidates} results), and merges the two lists into the final top {@code limit}.
     */
    @Override
    public List<RetrievedChunk> retrieveChunks(String query, String category, int limit) {
        String categoryFilter = StringUtils.hasText(category) ? category.strip() : null;
        int candidates = Math.max(settings.candidates(), limit);

        float[] queryEmbedding = embeddingClient.embed(query);
        List<ChunkHit> vectorHits = repository.searchByVector(queryEmbedding, categoryFilter, candidates);
        List<ChunkHit> textHits = repository.searchByText(query, categoryFilter, candidates);
        return RankFusion.fuse(vectorHits, textHits, settings.rrfK(), limit);
    }
}
