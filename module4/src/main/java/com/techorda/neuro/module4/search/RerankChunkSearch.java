package com.techorda.neuro.module4.search;

import com.techorda.neuro.module4.config.RagProperties;
import com.techorda.neuro.module4.retrieval.RetrievedChunk;
import com.techorda.neuro.module4.retrieval.ChunkRetriever;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Two-stage search: rewrite the question, fetch a wide candidate list with the hybrid search (cheap, high recall),
 * then let the LLM re-ranker keep only the chunks the answer needs (precise, small prompt).
 */
@Component
public class RerankChunkSearch implements ChunkSearchStrategy {

    private static final int LLM_CALLS = 2; // rewrite + re-rank

    private final ChunkRetriever retriever;
    private final QueryRewriter rewriter;
    private final LlmReranker reranker;
    private final int candidateCount;

    public RerankChunkSearch(ChunkRetriever retriever, QueryRewriter rewriter, LlmReranker reranker,
                                RagProperties properties) {
        this.retriever = retriever;
        this.rewriter = rewriter;
        this.reranker = reranker;
        this.candidateCount = properties.search().rerankCandidates();
    }

    @Override
    public String name() {
        return "rerank";
    }

    @Override
    public ChunkSearchResult search(String question, String category, int limit) {
        QueryRewriter.Rewrite rewrite = rewriter.rewrite(question);
        List<RetrievedChunk> candidates = retriever.retrieveChunks(rewrite.query(), category, Math.max(candidateCount, limit));
        // The re-ranker sees the question as typed (not the shortened query): it is the user's intent that matters.
        LlmReranker.Selection selection = reranker.select(question, candidates, limit);
        return new ChunkSearchResult(rewrite.query(), selection.chunks(), LLM_CALLS,
                rewrite.degraded() || selection.degraded());
    }
}
