package com.techorda.neuro.module4.search;

import com.techorda.neuro.module4.retrieval.ChunkRetriever;
import org.springframework.stereotype.Component;

/** Searches with the question exactly as typed (no LLM involved). */
@Component
public class PlainChunkSearch implements ChunkSearchStrategy {

    private final ChunkRetriever retriever;

    public PlainChunkSearch(ChunkRetriever retriever) {
        this.retriever = retriever;
    }

    @Override
    public String name() {
        return "plain";
    }

    @Override
    public ChunkSearchResult search(String question, String category, int limit) {
        return new ChunkSearchResult(question, retriever.retrieveChunks(question, category, limit), 0, false);
    }
}
