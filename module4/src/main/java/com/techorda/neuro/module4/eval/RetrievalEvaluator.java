package com.techorda.neuro.module4.eval;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.techorda.neuro.module4.config.RagProperties;
import com.techorda.neuro.module4.retrieval.RetrievedChunk;
import com.techorda.neuro.module4.retrieval.ChunkRetriever;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Measures how well retrieval finds the right document for a set of questions with known answers.
 * It checks the search only (no LLM calls), so it is cheap and repeatable after every change of chunking,
 * embedding model or search settings.
 */
@Service
public class RetrievalEvaluator {

    private final ChunkRetriever retriever;
    private final ObjectMapper objectMapper;
    private final Path questionsFile;

    /** @param properties source of the path to the questions file */
    public RetrievalEvaluator(ChunkRetriever retriever, ObjectMapper objectMapper, RagProperties properties) {
        this.retriever = retriever;
        this.objectMapper = objectMapper;
        this.questionsFile = Path.of(properties.evaluation().questionsPath());
    }

    /**
     * Evaluates the questions from the configured JSON file.
     *
     * @param k number of chunks retrieved per question
     */
    public EvaluationReport evaluate(int k) {
        return evaluate(loadQuestions(), k);
    }

    /**
     * Runs every question through the retriever and checks whether a chunk of the expected document is among
     * the top {@code k}. Computes hit rate@k and MRR.
     *
     * @param questions questions with the id of the document that answers each of them
     * @param k         number of chunks retrieved per question
     * @throws IllegalArgumentException if {@code questions} is empty
     */
    public EvaluationReport evaluate(List<EvaluationQuestion> questions, int k) {
        if (questions.isEmpty()) {
            throw new IllegalArgumentException("The evaluation set is empty");
        }
        List<EvaluationReport.Result> results = new ArrayList<>(questions.size());
        int hits = 0;
        double reciprocalRankSum = 0;
        for (EvaluationQuestion question : questions) {
            List<RetrievedChunk> retrieved = retriever.retrieveChunks(question.question(), null, k);
            List<String> documentIds = retrieved.stream().map(chunk -> chunk.chunk().documentId()).toList();
            int position = documentIds.indexOf(question.expectedDocumentId());
            Integer rank = position < 0 ? null : position + 1;
            if (rank != null) {
                hits++;
                reciprocalRankSum += 1.0 / rank;
            }
            results.add(new EvaluationReport.Result(
                    question.id(), question.question(), question.expectedDocumentId(), rank, documentIds));
        }
        return new EvaluationReport(k, questions.size(), (double) hits / questions.size(),
                reciprocalRankSum / questions.size(), List.copyOf(results));
    }

    /** Reads the evaluation questions from the JSON file. */
    private List<EvaluationQuestion> loadQuestions() {
        try {
            return objectMapper.readValue(questionsFile.toFile(), new TypeReference<>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the evaluation set " + questionsFile.toAbsolutePath(), e);
        }
    }
}
