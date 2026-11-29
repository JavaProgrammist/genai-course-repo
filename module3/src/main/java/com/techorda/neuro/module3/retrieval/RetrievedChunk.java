package com.techorda.neuro.module3.retrieval;

import com.techorda.neuro.module3.store.ChunkHit;

/**
 * A chunk selected for the answer.
 *
 * @param vectorRank  1-based position in the vector search, or null if that search did not return it
 * @param textRank    1-based position in the keyword search, or null if that search did not return it
 * @param fusedScore  Reciprocal Rank Fusion score (higher is better)
 */
public record RetrievedChunk(ChunkHit chunk, Integer vectorRank, Integer textRank, double fusedScore) {
}
