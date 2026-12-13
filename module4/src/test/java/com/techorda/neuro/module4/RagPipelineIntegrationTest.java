package com.techorda.neuro.module4;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.techorda.neuro.module4.embedding.EmbeddingClient;
import com.techorda.neuro.module4.eval.EvaluationReport;
import com.techorda.neuro.module4.eval.RetrievalEvaluator;
import com.techorda.neuro.module4.ingestion.IngestionResult;
import com.techorda.neuro.module4.ingestion.IngestionService;
import com.techorda.neuro.module4.llm.ChatMessage;
import com.techorda.neuro.module4.llm.LlmClient;
import com.techorda.neuro.module4.retrieval.HybridChunkRetriever;
import com.techorda.neuro.module4.retrieval.RetrievedChunk;
import com.techorda.neuro.module4.store.ChunkHit;
import com.techorda.neuro.module4.store.KnowledgeBaseRepository;
import com.techorda.neuro.module4.support.HashingEmbeddingClient;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Whole pipeline on a real PostgreSQL + pgvector (Testcontainers) with the real dataset. Models are replaced by
 * offline fakes, so the test needs Docker but no network or API key. It checks the plumbing (schema, vector and
 * keyword search, fusion, idempotent ingestion, REST API), not the semantic quality of a real embedding model:
 * that is measured with {@code POST /api/admin/evaluate} against the real models.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class RagPipelineIntegrationTest {

    private static final double MIN_HIT_RATE_AT_5 = 0.85;
    private static final int EVALUATION_K = 5;

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres"));

    @TestConfiguration
    static class OfflineModels {

        @Bean
        @Primary
        EmbeddingClient offlineEmbeddingClient() {
            return new HashingEmbeddingClient("offline-hashing");
        }

        @Bean
        @Primary
        LlmClient offlineLlmClient() {
            return new LlmClient() {
                @Override
                public String modelName() {
                    return "offline-llm";
                }

                @Override
                public String complete(List<ChatMessage> messages) {
                    String system = messages.get(0).content();
                    String user = messages.get(messages.size() - 1).content();
                    if (system.startsWith("Rewrite")) {
                        return user; // identity rewrite
                    }
                    if (system.startsWith("You select passages")) {
                        return "[1]"; // the re-ranker keeps the best first-stage chunk
                    }
                    return user.contains("<documents>") ? "Found it in the handbook [1]." : "I do not know.";
                }
            };
        }
    }

    @Autowired
    private IngestionService ingestionService;
    @Autowired
    private KnowledgeBaseRepository repository;
    @Autowired
    private HybridChunkRetriever retriever;
    @Autowired
    private RetrievalEvaluator evaluator;
    @Autowired
    private MockMvc mvc;

    @BeforeEach
    void indexDataset() {
        ingestionService.ingest(); // idempotent: only the first call embeds
    }

    private static long datasetFileCount() throws IOException {
        try (Stream<Path> files = Files.list(Path.of("data/handbook"))) {
            return files.filter(path -> path.toString().endsWith(".md")).count();
        }
    }

    @Test
    void ingest_realDataset_isStoredAndRepeatedRunEmbedsNothing() throws IOException {
        IngestionResult second = ingestionService.ingest();

        assertThat(repository.countDocuments()).isEqualTo(datasetFileCount());
        assertThat(repository.countChunks()).isGreaterThan(repository.countDocuments());
        assertThat(second.chunksEmbedded()).isZero();
        assertThat(second.chunksUnchanged()).isEqualTo((int) repository.countChunks());
        assertThat(repository.findCategories()).containsExactly("engineering", "hr", "operations", "process",
                "runbook", "security");
    }

    @Test
    void retrieve_question_findsTheRightDocumentAmongTheTopResults() {
        List<RetrievedChunk> result = retriever.retrieveChunks("How quickly must a SEV1 page be acknowledged?", null, 3);

        // The offline vectors are not semantic, so only "among the top 3" is asserted, not the exact rank.
        assertThat(result).extracting(chunk -> chunk.chunk().documentId()).contains("incident-response");
        assertThat(result).allSatisfy(chunk -> assertThat(chunk.fusedScore()).isPositive());
    }

    @Test
    void searchByText_rareTermOutweighsCommonWords() {
        // "SEV1" occurs in few chunks, "days"/"must" in many: the severity table must come first.
        List<ChunkHit> hits = repository.searchByText("SEV1 days must", null, 3);

        assertThat(hits).isNotEmpty();
        assertThat(hits.get(0).documentId()).isIn("incident-response", "oncall-policy");
        assertThat(hits).isSortedAccordingTo((a, b) -> Double.compare(b.score(), a.score()));
    }

    @Test
    void retrieve_categoryFilter_returnsOnlyThatCategory() {
        List<RetrievedChunk> result = retriever.retrieveChunks("approval of expenses and deployments", "hr", 5);

        assertThat(result).isNotEmpty();
        assertThat(result).allSatisfy(chunk -> assertThat(chunk.chunk().category()).isEqualTo("hr"));
    }

    @Test
    void searchByText_exactTechnicalTerm_isFoundByKeywordSearch() {
        List<ChunkHit> hits = repository.searchByText("kubectl rollout restart payment-api", null, 5);

        assertThat(hits).isNotEmpty();
        assertThat(hits.get(0).documentId()).isEqualTo("runbook-payment-service");
    }

    @Test
    void searchByText_onlyStopWords_returnsNothingInsteadOfFailing() {
        assertThat(repository.searchByText("the of and to", null, 5)).isEmpty();
    }

    @Test
    void searchByText_sqlMetacharacters_areTreatedAsPlainText() {
        long chunksBefore = repository.countChunks();

        repository.searchByText("'; DROP TABLE chunks; --", null, 5);
        retriever.retrieveChunks("'; DROP TABLE chunks; --", "' OR '1'='1", 5);

        assertThat(repository.countChunks()).isEqualTo(chunksBefore);
    }

    @Test
    void evaluate_withOfflineEmbeddings_meetsTheRegressionThreshold() {
        EvaluationReport report = evaluator.evaluate(EVALUATION_K);

        assertThat(report.questions()).isGreaterThanOrEqualTo(15);
        assertThat(report.hitRate())
                .as("hit rate@%d, failed questions: %s", EVALUATION_K,
                        report.results().stream().filter(r -> !r.hit()).map(EvaluationReport.Result::id).toList())
                .isGreaterThanOrEqualTo(MIN_HIT_RATE_AT_5);
    }

    @Test
    void api_chat_returnsAnswerWithSourcesAndPlainModelComparison() throws Exception {
        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON).content("""
                        {"question":"How quickly must a SEV1 page be acknowledged?","compare":true}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Found it in the handbook [1]."))
                .andExpect(jsonPath("$.baselineAnswer").value("I do not know."))
                // default strategy "plain-rerank": the re-ranker (fake: "[1]") keeps one chunk of the 10 candidates
                .andExpect(jsonPath("$.sources.length()").value(1))
                .andExpect(jsonPath("$.searchQuery").value("How quickly must a SEV1 page be acknowledged?"));
    }

    @Test
    void api_statusAndIngest_reportTheIndexedData() throws Exception {
        mvc.perform(get("/api/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.embeddingModel").value("offline-hashing"))
                .andExpect(jsonPath("$.chunks").value((int) repository.countChunks()));

        mvc.perform(post("/api/admin/ingest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chunksEmbedded").value(0));
    }

    @Test
    void api_benchmark_returnsMetricsForEveryDepthAndStrategy() throws Exception {
        mvc.perform(get("/api/admin/strategies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(org.hamcrest.Matchers.contains("plain", "plain-rerank", "rerank", "rewrite")));

        mvc.perform(post("/api/admin/benchmark").param("strategy", "plain-rerank").param("maxK", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.strategy").value("plain-rerank"))
                .andExpect(jsonPath("$.byK.length()").value(3))
                .andExpect(jsonPath("$.byK['5'].overall.cases").value(org.hamcrest.Matchers.greaterThanOrEqualTo(50)))
                .andExpect(jsonPath("$.byK['5'].overall.degradedShare").value(0.0))
                .andExpect(jsonPath("$.byK['5'].overall.avgLlmCalls").value(1.0));
    }

    @Test
    void api_benchmarkWithUnknownStrategy_isRejectedWithTheValidNames() throws Exception {
        mvc.perform(post("/api/admin/benchmark").param("strategy", "magic"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("plain-rerank")));
    }

    @Test
    void api_evaluateWithInvalidK_isRejected() throws Exception {
        mvc.perform(post("/api/admin/evaluate").param("k", "0")).andExpect(status().isBadRequest());
    }
}
