package com.techorda.neuro.module3.web;

import com.techorda.neuro.module3.embedding.EmbeddingClient;
import com.techorda.neuro.module3.eval.EvaluationReport;
import com.techorda.neuro.module3.eval.RetrievalEvaluator;
import com.techorda.neuro.module3.ingestion.IngestionResult;
import com.techorda.neuro.module3.ingestion.IngestionService;
import com.techorda.neuro.module3.llm.LlmClient;
import com.techorda.neuro.module3.store.KnowledgeBaseRepository;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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

    private final IngestionService ingestionService;
    private final RetrievalEvaluator evaluator;
    private final KnowledgeBaseRepository repository;
    private final LlmClient llmClient;
    private final EmbeddingClient embeddingClient;

    /** All collaborators are injected by Spring; the controller itself holds no state. */
    public AdminController(IngestionService ingestionService, RetrievalEvaluator evaluator,
                           KnowledgeBaseRepository repository, LlmClient llmClient,
                           EmbeddingClient embeddingClient) {
        this.ingestionService = ingestionService;
        this.evaluator = evaluator;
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
