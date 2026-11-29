package com.techorda.neuro.module3.retrieval;

import com.techorda.neuro.module3.store.ChunkHit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reciprocal Rank Fusion: merges ranked lists whose scores are not comparable (cosine similarity vs text rank).
 * A chunk's fused score is the sum over lists of {@code 1 / (k + rank)}; only positions matter.
 */
public final class RankFusion {

    private RankFusion() {
    }

    /**
     * Merges two ranked lists into one. A chunk found by both searches gets two contributions, so it rises
     * above chunks found by only one of them.
     *
     * @param vectorHits results of the vector search, best first
     * @param textHits   results of the keyword search, best first
     * @param k          RRF constant (60 is the value from the original paper); larger values flatten the ranking
     * @param limit      maximum number of results
     * @return up to {@code limit} chunks, best first; ties are broken by chunk id
     */
    public static List<RetrievedChunk> fuse(List<ChunkHit> vectorHits, List<ChunkHit> textHits, int k, int limit) {
        Map<String, Candidate> candidates = new LinkedHashMap<>();
        for (int i = 0; i < vectorHits.size(); i++) {
            ChunkHit hit = vectorHits.get(i);
            candidates.computeIfAbsent(hit.chunkId(), id -> new Candidate(hit)).vectorRank = i + 1;
        }
        for (int i = 0; i < textHits.size(); i++) {
            ChunkHit hit = textHits.get(i);
            candidates.computeIfAbsent(hit.chunkId(), id -> new Candidate(hit)).textRank = i + 1;
        }

        List<RetrievedChunk> fused = new ArrayList<>(candidates.size());
        for (Candidate candidate : candidates.values()) {
            double score = reciprocal(candidate.vectorRank, k) + reciprocal(candidate.textRank, k);
            fused.add(new RetrievedChunk(candidate.hit, candidate.vectorRank, candidate.textRank, score));
        }
        // Stable tie-break by chunk id keeps the order deterministic.
        fused.sort(Comparator.comparingDouble(RetrievedChunk::fusedScore).reversed()
                .thenComparing(chunk -> chunk.chunk().chunkId()));
        return fused.size() > limit ? List.copyOf(fused.subList(0, limit)) : List.copyOf(fused);
    }

    /** The {@code 1 / (k + rank)} part of one list; a chunk missing from the list contributes nothing. */
    private static double reciprocal(Integer rank, int k) {
        return rank == null ? 0.0 : 1.0 / (k + rank);
    }

    /** Mutable accumulator: one chunk with its position in each list (null = not returned by that search). */
    private static final class Candidate {
        private final ChunkHit hit;
        private Integer vectorRank;
        private Integer textRank;

        private Candidate(ChunkHit hit) {
            this.hit = hit;
        }
    }
}
