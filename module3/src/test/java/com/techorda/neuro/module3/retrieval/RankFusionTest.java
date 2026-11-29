package com.techorda.neuro.module3.retrieval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.techorda.neuro.module3.store.ChunkHit;
import java.util.List;
import org.junit.jupiter.api.Test;

class RankFusionTest {

    private static final int K = 60;

    private static ChunkHit hit(String id) {
        return new ChunkHit(id, "doc-" + id, "Title " + id, "process", "1", "Path " + id, "text " + id, 0.5);
    }

    @Test
    void fuse_chunkFoundByBothSearches_beatsChunkFoundByOne() {
        List<RetrievedChunk> result = RankFusion.fuse(
                List.of(hit("a"), hit("b")), List.of(hit("c"), hit("b")), K, 10);

        assertThat(result).extracting(r -> r.chunk().chunkId()).containsExactly("b", "a", "c");
        RetrievedChunk b = result.get(0);
        assertThat(b.vectorRank()).isEqualTo(2);
        assertThat(b.textRank()).isEqualTo(2);
        assertThat(b.fusedScore()).isCloseTo(2.0 / (K + 2), within(1e-12));
    }

    @Test
    void fuse_chunkFoundByOneSearch_keepsOtherRankNull() {
        List<RetrievedChunk> result = RankFusion.fuse(List.of(hit("a")), List.of(), K, 10);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).vectorRank()).isEqualTo(1);
        assertThat(result.get(0).textRank()).isNull();
        assertThat(result.get(0).fusedScore()).isCloseTo(1.0 / (K + 1), within(1e-12));
    }

    @Test
    void fuse_respectsLimit() {
        List<RetrievedChunk> result = RankFusion.fuse(
                List.of(hit("a"), hit("b"), hit("c")), List.of(hit("d"), hit("e")), K, 2);

        assertThat(result).hasSize(2);
    }

    @Test
    void fuse_equalScores_areOrderedByChunkIdDeterministically() {
        // "z" is first in vector search, "y" first in text search: identical scores.
        List<RetrievedChunk> result = RankFusion.fuse(List.of(hit("z")), List.of(hit("y")), K, 10);

        assertThat(result).extracting(r -> r.chunk().chunkId()).containsExactly("y", "z");
    }

    @Test
    void fuse_bothEmpty_returnsEmpty() {
        assertThat(RankFusion.fuse(List.of(), List.of(), K, 5)).isEmpty();
    }
}
