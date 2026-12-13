package com.techorda.neuro.module4.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.techorda.neuro.module4.retrieval.RetrievedChunk;
import com.techorda.neuro.module4.retrieval.ChunkRetriever;
import com.techorda.neuro.module4.store.ChunkHit;
import com.techorda.neuro.module4.support.TestSettings;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RetrievalEvaluatorTest {

    private static RetrievedChunk chunkOf(String documentId) {
        ChunkHit hit = new ChunkHit(documentId + "#0", documentId, documentId, "c", "1", "p", "t", 0.5);
        return new RetrievedChunk(hit, 1, 1, 0.03);
    }

    /** Fake search: returns the configured documents for a question text. */
    private static ChunkRetriever retrieverReturning(Map<String, List<String>> documentsByQuestion) {
        return (query, category, limit) -> documentsByQuestion.getOrDefault(query, List.of()).stream()
                .limit(limit).map(RetrievalEvaluatorTest::chunkOf).toList();
    }

    private RetrievalEvaluator evaluator(ChunkRetriever retriever) {
        return new RetrievalEvaluator(retriever, new ObjectMapper(), TestSettings.properties(false, "x"));
    }

    @Test
    void evaluate_computesHitRateAndMeanReciprocalRank() {
        ChunkRetriever retriever = retrieverReturning(Map.of(
                "q1", List.of("doc-a", "doc-b"),          // expected doc-a at rank 1
                "q2", List.of("doc-x", "doc-b", "doc-y"), // expected doc-b at rank 2
                "q3", List.of("doc-x", "doc-y")));        // expected doc-z not found
        List<EvaluationQuestion> questions = List.of(
                new EvaluationQuestion("1", "q1", "doc-a"),
                new EvaluationQuestion("2", "q2", "doc-b"),
                new EvaluationQuestion("3", "q3", "doc-z"));

        EvaluationReport report = evaluator(retriever).evaluate(questions, 3);

        assertThat(report.k()).isEqualTo(3);
        assertThat(report.questions()).isEqualTo(3);
        assertThat(report.hitRate()).isCloseTo(2.0 / 3, within(1e-12));
        assertThat(report.mrr()).isCloseTo((1.0 + 0.5 + 0.0) / 3, within(1e-12));
        assertThat(report.results()).extracting(EvaluationReport.Result::rank).containsExactly(1, 2, null);
        assertThat(report.results()).extracting(EvaluationReport.Result::hit).containsExactly(true, true, false);
    }

    @Test
    void evaluate_onlyLooksAtTheTopK() {
        ChunkRetriever retriever = retrieverReturning(Map.of("q1", List.of("doc-x", "doc-a")));

        EvaluationReport report = evaluator(retriever).evaluate(List.of(new EvaluationQuestion("1", "q1", "doc-a")), 1);

        assertThat(report.hitRate()).isZero();
    }

    @Test
    void evaluate_emptySet_isRejected() {
        assertThatThrownBy(() -> evaluator(retrieverReturning(Map.of())).evaluate(List.of(), 5))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void evaluate_projectQuestionFile_isValidAndPointsToExistingDocuments() throws Exception {
        List<EvaluationQuestion> questions = new ObjectMapper().readValue(
                java.nio.file.Path.of("data/eval/questions.json").toFile(),
                new com.fasterxml.jackson.core.type.TypeReference<>() { });
        List<String> documentIds;
        try (var files = java.nio.file.Files.list(java.nio.file.Path.of("data/handbook"))) {
            documentIds = files.map(path -> path.getFileName().toString().replace(".md", "")).toList();
        }

        assertThat(questions).hasSizeGreaterThanOrEqualTo(15);
        assertThat(questions).extracting(EvaluationQuestion::expectedDocumentId).isSubsetOf(documentIds);
        assertThat(questions).extracting(EvaluationQuestion::id).doesNotHaveDuplicates();
    }
}
