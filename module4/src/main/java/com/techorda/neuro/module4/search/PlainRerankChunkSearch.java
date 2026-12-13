package com.techorda.neuro.module4.search;

import com.techorda.neuro.module4.config.RagProperties;
import com.techorda.neuro.module4.retrieval.RetrievedChunk;
import com.techorda.neuro.module4.retrieval.ChunkRetriever;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Like {@link RerankChunkSearch} but without the query rewrite: the hybrid search runs on the question as typed
 * and only the re-ranker uses the LLM. One LLM call instead of two; the re-ranker reads the original question, so
 * paraphrases and non-English questions are judged against the real intent, not against a shortened query.
 */
@Component
public class PlainRerankChunkSearch implements ChunkSearchStrategy {

    private static final int LLM_CALLS = 1; // re-rank only

    private final ChunkRetriever retriever;
    private final LlmReranker reranker;
    private final int candidateCount;

    public PlainRerankChunkSearch(ChunkRetriever retriever, LlmReranker reranker, RagProperties properties) {
        this.retriever = retriever;
        this.reranker = reranker;
        this.candidateCount = properties.search().rerankCandidates();
    }

    @Override
    public String name() {
        return "plain-rerank";
    }

    @Override
    public ChunkSearchResult search(String question, String category, int limit) {
        List<RetrievedChunk> candidates = retriever.retrieveChunks(question, category, Math.max(candidateCount, limit));
        LlmReranker.Selection selection = reranker.select(question, candidates, limit);
        return new ChunkSearchResult(question, selection.chunks(), LLM_CALLS, selection.degraded());
    }
}
