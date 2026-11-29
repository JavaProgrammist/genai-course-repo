package com.techorda.neuro.module3.retrieval;

import java.util.List;

/** Finds the chunks most relevant to a query. */
public interface Retriever {

    /**
     * Searches the knowledge base for the chunks that best match the query.
     *
     * @param query    the search text (the user's question or its rewritten form)
     * @param category optional metadata filter (document category); null or blank means no filter
     * @param limit    maximum number of chunks, best first
     */
    List<RetrievedChunk> retrieve(String query, String category, int limit);
}
