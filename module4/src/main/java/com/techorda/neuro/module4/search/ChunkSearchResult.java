package com.techorda.neuro.module4.search;

import com.techorda.neuro.module4.retrieval.RetrievedChunk;
import java.util.List;

/**
 * Result of the search stage of the RAG pipeline.
 *
 * @param searchQuery the text that was finally used for searching (after any rewriting)
 * @param chunks      chunks for the prompt, best first
 * @param llmCalls    how many LLM requests the search stage needed (cost indicator)
 * @param degraded    true if an LLM step failed and the stage fell back to simpler behaviour; the result is still
 *                    usable, but a benchmark run with degraded cases does not measure the strategy as designed
 */
public record ChunkSearchResult(String searchQuery, List<RetrievedChunk> chunks, int llmCalls, boolean degraded) {
}
