package com.techorda.neuro.module4.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.techorda.neuro.module4.config.RagProperties;
import com.techorda.neuro.module4.llm.Sleeper;
import com.techorda.neuro.module4.retrieval.RetrievedChunk;
import com.techorda.neuro.module4.search.ChunkSearchResult;
import com.techorda.neuro.module4.search.ChunkSearchStrategy;
import com.techorda.neuro.module4.search.ChunkSearchStrategies;
import com.techorda.neuro.module4.store.ChunkHit;
import com.techorda.neuro.module4.store.KnowledgeBaseRepository;
import com.techorda.neuro.module4.support.TestSettings;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RetrievalBenchmarkTest {

    private static final String SEV1 = "SEV1 must be acknowledged within 5 minutes.";
    private static final String DEPLOY = "Deploy Monday to Thursday.";
    private static final String ROLLBACK = "Rollback uses nimbusctl.";
    private static final List<String> INDEXED = List.of(SEV1, DEPLOY, ROLLBACK);

    private final KnowledgeBaseRepository repository = mock(KnowledgeBaseRepository.class);
    private final Sleeper sleeper = mock(Sleeper.class);

    private static RetrievedChunk chunk(String content) {
        return new RetrievedChunk(new ChunkHit(content, "doc", "Doc", "c", "1", "Doc > Section", content, 0.5), 1, 1, 0.03);
    }

    /** Fake strategy named "plain": returns canned chunk texts per question; the question "bad" is degraded. */
    private static ChunkSearchStrategy fakeStrategy(Map<String, List<String>> chunksByQuestion) {
        return new ChunkSearchStrategy() {
            @Override
            public String name() {
                return "plain";
            }

            @Override
            public ChunkSearchResult search(String question, String category, int limit) {
                List<RetrievedChunk> chunks = chunksByQuestion.getOrDefault(question, List.of()).stream()
                        .limit(limit).map(RetrievalBenchmarkTest::chunk).toList();
                return new ChunkSearchResult("q:" + question, chunks, 1, question.equals("bad"));
            }
        };
    }

    private RetrievalBenchmark benchmark() {
        RagProperties properties = TestSettings.properties(false, "x"); // active strategy: "plain"
        ChunkSearchStrategies strategies = new ChunkSearchStrategies(List.of(fakeStrategy(Map.of())), properties);
        return new RetrievalBenchmark(strategies, repository, new ObjectMapper(), properties, sleeper);
    }

    @Test
    void run_computesRecallMrrPrecisionAndGroupsByType() {
        when(repository.findAllChunkContents()).thenReturn(INDEXED);
        ChunkSearchStrategy strategy = fakeStrategy(Map.of(
                "q1", List.of(SEV1, ROLLBACK),
                "q2", List.of(ROLLBACK, DEPLOY),
                "q3", List.of(ROLLBACK)));
        List<BenchmarkCase> cases = List.of(
                new BenchmarkCase("1", "direct", "q1", List.of("acknowledged within 5 minutes")),   // rank 1
                new BenchmarkCase("2", "direct", "q2", List.of("Monday to Thursday")),               // rank 2
                new BenchmarkCase("3", "multi", "q3", List.of("nimbusctl", "Monday to Thursday")));  // 1 of 2 found

        BenchmarkReport report = benchmark().run(strategy, cases, 5, Duration.ZERO);
        BenchmarkReport.Metrics overall = report.byK().get(5).overall();

        assertThat(report.strategy()).isEqualTo("plain");
        assertThat(overall.cases()).isEqualTo(3);
        assertThat(overall.hitRate()).isEqualTo(1.0);
        assertThat(overall.recall()).isCloseTo((1 + 1 + 0.5) / 3, within(1e-9));
        assertThat(overall.fullRecall()).isCloseTo(2.0 / 3, within(1e-9));
        assertThat(overall.mrr()).isCloseTo((1 + 0.5 + 1) / 3, within(1e-9));
        // precision: q1 1 of 2 chunks relevant, q2 1 of 2, q3 1 of 1
        assertThat(overall.precision()).isCloseTo((0.5 + 0.5 + 1.0) / 3, within(1e-9));
        assertThat(overall.avgContextChunks()).isCloseTo(5.0 / 3, within(1e-9));
        assertThat(overall.avgLlmCalls()).isEqualTo(1.0);
        assertThat(overall.degradedShare()).isZero();
        assertThat(report.byK().get(5).byType()).containsOnlyKeys("direct", "multi");
        assertThat(report.byK().get(5).byType().get("direct").recall()).isEqualTo(1.0);
        assertThat(report.cases().get(2).searchQuery()).isEqualTo("q:q3");
    }

    @Test
    void run_reportsSmallerDepthsFromTheSameRankedList() {
        when(repository.findAllChunkContents()).thenReturn(INDEXED);
        ChunkSearchStrategy strategy = fakeStrategy(Map.of("q", List.of(ROLLBACK, DEPLOY, SEV1)));
        List<BenchmarkCase> cases = List.of(new BenchmarkCase("1", "t", "q", List.of("Monday to Thursday")));

        BenchmarkReport report = benchmark().run(strategy, cases, 5, Duration.ZERO);

        assertThat(report.byK()).containsOnlyKeys(1, 3, 5);
        assertThat(report.byK().get(1).overall().recall()).isZero();
        assertThat(report.byK().get(1).overall().precision()).isZero();
        assertThat(report.byK().get(1).overall().avgContextChunks()).isEqualTo(1.0);
        assertThat(report.byK().get(3).overall().recall()).isEqualTo(1.0);
        assertThat(report.byK().get(3).overall().mrr()).isEqualTo(0.5);
        assertThat(report.byK().get(3).overall().precision()).isCloseTo(1.0 / 3, within(1e-9));
    }

    @Test
    void run_strategyReturningNothing_hasZeroPrecisionAndZeroChunks() {
        when(repository.findAllChunkContents()).thenReturn(INDEXED);
        List<BenchmarkCase> cases = List.of(new BenchmarkCase("1", "t", "q", List.of("Monday to Thursday")));

        BenchmarkReport.Metrics overall = benchmark().run(fakeStrategy(Map.of()), cases, 5, Duration.ZERO).byK().get(5).overall();

        assertThat(overall.precision()).isZero();
        assertThat(overall.avgContextChunks()).isZero();
        assertThat(overall.recall()).isZero();
    }

    @Test
    void run_countsDegradedCases() {
        when(repository.findAllChunkContents()).thenReturn(INDEXED);
        List<BenchmarkCase> cases = List.of(
                new BenchmarkCase("1", "t", "ok", List.of("Monday to Thursday")),
                new BenchmarkCase("2", "t", "bad", List.of("Monday to Thursday")));

        BenchmarkReport report = benchmark().run(fakeStrategy(Map.of()), cases, 5, Duration.ZERO);

        assertThat(report.byK().get(5).overall().degradedShare()).isEqualTo(0.5);
        assertThat(report.cases()).extracting(BenchmarkReport.CaseResult::degraded).containsExactly(false, true);
    }

    @Test
    void run_pausesBetweenQuestionsButNotBeforeTheFirst() {
        when(repository.findAllChunkContents()).thenReturn(INDEXED);
        List<BenchmarkCase> cases = List.of(
                new BenchmarkCase("1", "t", "a", List.of("Monday to Thursday")),
                new BenchmarkCase("2", "t", "b", List.of("Monday to Thursday")),
                new BenchmarkCase("3", "t", "c", List.of("Monday to Thursday")));

        benchmark().run(fakeStrategy(Map.of()), cases, 5, Duration.ofSeconds(4));

        verify(sleeper, times(2)).sleep(Duration.ofSeconds(4));
    }

    @Test
    void run_doesNotPauseWhenTheStrategyUsesNoLlm() {
        when(repository.findAllChunkContents()).thenReturn(INDEXED);
        ChunkSearchStrategy noLlm = new ChunkSearchStrategy() {
            @Override
            public String name() {
                return "plain";
            }

            @Override
            public ChunkSearchResult search(String question, String category, int limit) {
                return new ChunkSearchResult(question, List.of(), 0, false);
            }
        };
        List<BenchmarkCase> cases = List.of(
                new BenchmarkCase("1", "t", "a", List.of("Monday to Thursday")),
                new BenchmarkCase("2", "t", "b", List.of("Monday to Thursday")));

        benchmark().run(noLlm, cases, 5, Duration.ofSeconds(4));

        verify(sleeper, org.mockito.Mockito.never()).sleep(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void depths_areOneThreeAndMax() {
        assertThat(RetrievalBenchmark.depths(5)).containsExactly(1, 3, 5);
        assertThat(RetrievalBenchmark.depths(3)).containsExactly(1, 3);
        assertThat(RetrievalBenchmark.depths(10)).containsExactly(1, 3, 10);
    }

    @Test
    void run_evidenceMissingFromIndex_failsLoudly() {
        when(repository.findAllChunkContents()).thenReturn(INDEXED);
        List<BenchmarkCase> cases = List.of(new BenchmarkCase("x1", "t", "q", List.of("not in any chunk")));

        assertThatThrownBy(() -> benchmark().run(fakeStrategy(Map.of()), cases, 5, Duration.ZERO))
                .isInstanceOf(BenchmarkDataException.class).hasMessageContaining("x1");
    }

    @Test
    void run_emptyBenchmark_isRejected() {
        assertThatThrownBy(() -> benchmark().run(fakeStrategy(Map.of()), List.of(), 5, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void benchmarkCase_withoutEvidence_isRejected() {
        assertThatThrownBy(() -> new BenchmarkCase("1", "t", "q", List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
