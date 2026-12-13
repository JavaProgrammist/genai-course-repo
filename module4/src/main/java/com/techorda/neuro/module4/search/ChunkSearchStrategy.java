package com.techorda.neuro.module4.search;

/**
 * The search stage of the RAG pipeline: from the user's question to the chunks that go into the prompt.
 * Implementations are interchangeable strategies, so they can be benchmarked against each other.
 */
public interface ChunkSearchStrategy {

    /** Unique strategy name, used in {@code rag.search.strategy} and in benchmark reports. */
    String name();

    /**
     * Finds the chunks that best answer the question.
     *
     * @param question the user's question as typed
     * @param category optional document category filter (null for none)
     * @param limit    maximum number of chunks to return
     */
    ChunkSearchResult search(String question, String category, int limit);
}
