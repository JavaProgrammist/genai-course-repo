package com.techorda.neuro.module4.web;

import com.techorda.neuro.module4.embedding.EmbeddingClient;
import com.techorda.neuro.module4.eval.BenchmarkReport;
import com.techorda.neuro.module4.eval.EvaluationReport;
import com.techorda.neuro.module4.eval.RetrievalBenchmark;
import com.techorda.neuro.module4.eval.RetrievalEvaluator;
import com.techorda.neuro.module4.ingestion.IngestionResult;
import com.techorda.neuro.module4.ingestion.IngestionService;
import com.techorda.neuro.module4.llm.LlmClient;
import com.techorda.neuro.module4.search.ChunkSearchStrategies;
import com.techorda.neuro.module4.store.KnowledgeBaseRepository;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Duration;
import java.util.List;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Operations for the dataset and the system state. There is no authentication: the server listens on
 * loopback only (see {@code server.address}); add security before exposing it.
 */
@Validated
@RestController
@RequestMapping("/api")
public class AdminController {

    private static final int MAX_EVALUATION_K = 20;
    private static final long MAX_PAUSE_MS = 60_000;

    private final IngestionService ingestionService;
    private final RetrievalEvaluator evaluator;
    private final RetrievalBenchmark benchmark;
    private final ChunkSearchStrategies chunkSearchStrategies;
    private final KnowledgeBaseRepository repository;
    private final LlmClient llmClient;
    private final EmbeddingClient embeddingClient;

    /** All collaborators are injected by Spring; the controller itself holds no state. */
    public AdminController(IngestionService ingestionService, RetrievalEvaluator evaluator,
                           RetrievalBenchmark benchmark, ChunkSearchStrategies chunkSearchStrategies,
                           KnowledgeBaseRepository repository, LlmClient llmClient,
                           EmbeddingClient embeddingClient) {
        this.ingestionService = ingestionService;
        this.evaluator = evaluator;
        this.benchmark = benchmark;
        this.chunkSearchStrategies = chunkSearchStrategies;
        this.repository = repository;
        this.llmClient = llmClient;
        this.embeddingClient = embeddingClient;
    }

    /** {@code POST /api/admin/ingest}: (re)indexes the dataset folder. Safe to repeat: unchanged chunks are not embedded again. */
    @PostMapping("/admin/ingest")
    public IngestionResult ingest() {
        return ingestionService.ingest();
    }

    /**
     * {@code POST /api/admin/evaluate?k=}: retrieval quality over the evaluation set (hit rate and MRR).
     *
     * @param k chunks retrieved per question, from 1 to {@value #MAX_EVALUATION_K}
     */
    @PostMapping("/admin/evaluate")
    public EvaluationReport evaluate(@RequestParam(defaultValue = "5") @Min(1) @Max(MAX_EVALUATION_K) int k) {
        return evaluator.evaluate(k);
    }

    /**
     * {@code POST /api/admin/benchmark?strategy=&maxK=&pauseMs=}: chunk-level benchmark of one search strategy
     * (recall, MRR, precision, latency, LLM calls; overall and per question type, for k = 1, 3 and maxK).
     *
     * @param strategy a name from {@code GET /api/admin/strategies}; defaults to the active strategy
     * @param maxK     chunks given to the prompt per question, from 3 to {@value #MAX_EVALUATION_K}
     * @param pauseMs  wait between questions in milliseconds, to stay under the rate limit of the model provider
     */
    @PostMapping("/admin/benchmark")
    public BenchmarkReport runBenchmark(@RequestParam(required = false) String strategy,
                                        @RequestParam(defaultValue = "5") @Min(3) @Max(MAX_EVALUATION_K) int maxK,
                                        @RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAUSE_MS) long pauseMs) {
        String name = strategy == null ? chunkSearchStrategies.active().name() : strategy;
        return benchmark.run(name, maxK, Duration.ofMillis(pauseMs));
    }

    /** {@code GET /api/admin/strategies}: names of the search strategies that can be benchmarked. */
    @GetMapping("/admin/strategies")
    public List<String> strategies() {
        return chunkSearchStrategies.names();
    }

    /** {@code GET /api/status}: what is indexed and which models are used. */
    @GetMapping("/status")
    public Status status() {
        return new Status(repository.countDocuments(), repository.countChunks(),
                llmClient.modelName(), embeddingClient.modelName(), embeddingClient.dimensions());
    }

    /** Response of {@code GET /api/status}. */
    public record Status(long documents, long chunks, String chatModel, String embeddingModel,
                         int embeddingDimensions) {
    }
}
