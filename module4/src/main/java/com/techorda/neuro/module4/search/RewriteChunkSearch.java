package com.techorda.neuro.module4.search;

import com.techorda.neuro.module4.retrieval.ChunkRetriever;
import org.springframework.stereotype.Component;

/** The Module 3 production behaviour: the LLM rewrites the question into one English query, then hybrid search. */
@Component
public class RewriteChunkSearch implements ChunkSearchStrategy {

    private final ChunkRetriever retriever;
    private final QueryRewriter rewriter;

    public RewriteChunkSearch(ChunkRetriever retriever, QueryRewriter rewriter) {
        this.retriever = retriever;
        this.rewriter = rewriter;
    }

    @Override
    public String name() {
        return "rewrite";
    }

    @Override
    public ChunkSearchResult search(String question, String category, int limit) {
        QueryRewriter.Rewrite rewrite = rewriter.rewrite(question);
        return new ChunkSearchResult(rewrite.query(), retriever.retrieveChunks(rewrite.query(), category, limit), 1,
                rewrite.degraded());
    }
}
