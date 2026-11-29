package com.techorda.neuro.module3.eval;

import java.util.List;

/**
 * Retrieval quality over the evaluation set.
 *
 * @param k       number of chunks retrieved per question
 * @param hitRate share of questions whose expected document is among the top {@code k} chunks
 * @param mrr     mean reciprocal rank of the first chunk of the expected document (0 when missing)
 */
public record EvaluationReport(int k, int questions, double hitRate, double mrr, List<Result> results) {

    /**
     * @param rank 1-based position of the first chunk of the expected document, or null if it was not retrieved
     */
    public record Result(String id, String question, String expectedDocumentId, Integer rank, List<String> retrieved) {

        /** True if the expected document was among the retrieved chunks. */
        public boolean hit() {
            return rank != null;
        }
    }
}
