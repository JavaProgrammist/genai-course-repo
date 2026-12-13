package com.techorda.neuro.module4.eval;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.techorda.neuro.module4.config.RagProperties;
import com.techorda.neuro.module4.eval.BenchmarkReport.AtDepth;
import com.techorda.neuro.module4.eval.BenchmarkReport.CaseResult;
import com.techorda.neuro.module4.eval.BenchmarkReport.Metrics;
import com.techorda.neuro.module4.llm.Sleeper;
import com.techorda.neuro.module4.retrieval.RetrievedChunk;
import com.techorda.neuro.module4.search.ChunkSearchResult;
import com.techorda.neuro.module4.search.ChunkSearchStrategy;
import com.techorda.neuro.module4.search.ChunkSearchStrategies;
import com.techorda.neuro.module4.store.KnowledgeBaseRepository;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Chunk-level retrieval benchmark of the whole search stage (query rewriting included, exactly as in chat).
 * It needs no answer generation: the quality of the context that reaches the prompt is measured directly,
 * which makes runs cheap, repeatable and comparable between strategies.
 */
@Service
public class RetrievalBenchmark {

    private static final long NANOS_PER_MILLI = 1_000_000L;

    private final ChunkSearchStrategies strategies;
    private final KnowledgeBaseRepository repository;
    private final ObjectMapper objectMapper;
    private final Path benchmarkFile;
    private final Sleeper sleeper;

    @Autowired
    public RetrievalBenchmark(ChunkSearchStrategies strategies, KnowledgeBaseRepository repository,
                              ObjectMapper objectMapper, RagProperties properties) {
        this(strategies, repository, objectMapper, properties, Sleeper.THREAD_SLEEP);
    }

    RetrievalBenchmark(ChunkSearchStrategies strategies, KnowledgeBaseRepository repository, ObjectMapper objectMapper,
                       RagProperties properties, Sleeper sleeper) {
        this.strategies = strategies;
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.benchmarkFile = Path.of(properties.evaluation().benchmarkPath());
        this.sleeper = sleeper;
    }

    /**
     * Runs the configured benchmark file through one strategy.
     *
     * @param strategy name of a search strategy
     * @param maxK     search depth; the report also contains the smaller depths 1 and 3
     * @param pause    wait after each question that used the LLM, to stay under the provider rate limit
     * @throws BenchmarkDataException if some evidence string occurs in no indexed chunk (wrong data or empty index)
     */
    public BenchmarkReport run(String strategy, int maxK, Duration pause) {
        return run(strategies.get(strategy), loadCases(), maxK, pause);
    }

    BenchmarkReport run(ChunkSearchStrategy strategy, List<BenchmarkCase> cases, int maxK, Duration pause) {
        if (cases.isEmpty()) {
            throw new IllegalArgumentException("The benchmark is empty");
        }
        verifyEvidenceIsIndexed(cases);
        List<CaseResult> results = new ArrayList<>(cases.size());
        boolean previousUsedLlm = false;
        for (BenchmarkCase benchmarkCase : cases) {
            if (previousUsedLlm && !pause.isZero()) {
                sleeper.sleep(pause); // only LLM steps are rate-limited
            }
            CaseResult result = measure(strategy, benchmarkCase, maxK);
            previousUsedLlm = result.llmCalls() > 0;
            results.add(result);
        }
        Map<Integer, AtDepth> byK = new LinkedHashMap<>();
        for (int k : depths(maxK)) {
            byK.put(k, atDepth(results, k));
        }
        return new BenchmarkReport(strategy.name(), maxK, byK, List.copyOf(results));
    }

    /** The depths that are reported: 1, 3 and the maximum (small prompts, medium prompts, the production size). */
    static List<Integer> depths(int maxK) {
        return List.of(1, 3, maxK).stream().filter(k -> k <= maxK).distinct().sorted().toList();
    }

    private static AtDepth atDepth(List<CaseResult> results, int k) {
        Map<String, Metrics> byType = results.stream().collect(Collectors.groupingBy(CaseResult::type,
                LinkedHashMap::new, Collectors.collectingAndThen(Collectors.toList(), group -> Metrics.of(group, k))));
        return new AtDepth(Metrics.of(results, k), byType);
    }

    private CaseResult measure(ChunkSearchStrategy strategy, BenchmarkCase benchmarkCase, int maxK) {
        long start = System.nanoTime();
        ChunkSearchResult searchResult = strategy.search(benchmarkCase.question(), null, maxK);
        long latencyMs = (System.nanoTime() - start) / NANOS_PER_MILLI;

        List<RetrievedChunk> chunks = searchResult.chunks();
        List<Integer> ranks = benchmarkCase.evidence().stream().map(evidence -> rankOf(chunks, evidence)).toList();
        List<String> retrieved = chunks.stream()
                .map(chunk -> chunk.chunk().documentId() + " > " + chunk.chunk().headingPath()).toList();
        List<Boolean> relevant = chunks.stream().map(chunk -> benchmarkCase.evidence().stream()
                .anyMatch(evidence -> EvidenceMatcher.contains(chunk.chunk().content(), evidence))).toList();
        return new CaseResult(benchmarkCase.id(), benchmarkCase.type(), benchmarkCase.question(),
                searchResult.searchQuery(), ranks, retrieved, relevant, latencyMs, searchResult.llmCalls(), searchResult.degraded());
    }

    /** 1-based position of the first chunk that contains the evidence, or null. */
    private static Integer rankOf(List<RetrievedChunk> chunks, String evidence) {
        for (int i = 0; i < chunks.size(); i++) {
            if (EvidenceMatcher.contains(chunks.get(i).chunk().content(), evidence)) {
                return i + 1;
            }
        }
        return null;
    }

    /** A benchmark whose gold facts are not in the index would silently score zero; fail loudly instead. */
    private void verifyEvidenceIsIndexed(List<BenchmarkCase> cases) {
        List<String> contents = repository.findAllChunkContents();
        List<String> missing = cases.stream()
                .flatMap(c -> c.evidence().stream().map(evidence -> Map.entry(c.id(), evidence)))
                .filter(entry -> contents.stream().noneMatch(text -> EvidenceMatcher.contains(text, entry.getValue())))
                .map(entry -> entry.getKey() + ": \"" + entry.getValue() + "\"")
                .toList();
        if (!missing.isEmpty()) {
            throw new BenchmarkDataException("Evidence not found in any indexed chunk (index the dataset first?): "
                    + missing);
        }
    }

    private List<BenchmarkCase> loadCases() {
        try {
            return objectMapper.readValue(benchmarkFile.toFile(), new TypeReference<>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the benchmark " + benchmarkFile.toAbsolutePath(), e);
        }
    }
}
