package com.techorda.neuro.module4.eval;

import java.util.List;
import java.util.Map;

/**
 * Result of one benchmark run of one search strategy. The strategy searches once per question with the largest
 * depth; the quality at a smaller depth {@code k} is read from the first {@code k} chunks of the same ranked list,
 * which is exactly what a prompt limited to {@code k} chunks would receive.
 *
 * @param strategy search strategy that was measured
 * @param maxK     depth of the search that produced the ranked lists
 * @param byK      metrics for every measured depth, keyed by k
 */
public record BenchmarkReport(String strategy, int maxK, Map<Integer, AtDepth> byK, List<CaseResult> cases) {

    /**
     * Metrics at one depth.
     *
     * @param overall metrics over all cases
     * @param byType  metrics per question type, to show where a strategy is weak
     */
    public record AtDepth(Metrics overall, Map<String, Metrics> byType) {
    }

    /**
     * Aggregated quality and cost.
     *
     * @param hitRate          share of questions with at least one relevant chunk in the top k
     * @param recall           mean share of the evidence found in the top k
     * @param fullRecall       share of questions whose evidence was found completely
     * @param mrr              mean reciprocal rank of the first relevant chunk (0 when none)
     * @param precision        context precision: mean share of the chunks given to the prompt that contain evidence
     * @param avgContextChunks mean number of chunks given to the prompt (context size, a cost indicator)
     * @param avgLatencyMs     mean time of the search stage per question
     * @param avgLlmCalls      mean number of LLM requests of the search stage per question
     * @param degradedShare    share of questions where an LLM step failed and a fallback was used (should be 0)
     */
    public record Metrics(int cases, double hitRate, double recall, double fullRecall, double mrr, double precision,
                          double avgContextChunks, double avgLatencyMs, double avgLlmCalls, double degradedShare) {

        static Metrics of(List<CaseResult> results, int k) {
            int n = results.size();
            return new Metrics(n,
                    results.stream().filter(r -> r.hit(k)).count() / (double) n,
                    results.stream().mapToDouble(r -> r.recall(k)).average().orElse(0),
                    results.stream().filter(r -> r.complete(k)).count() / (double) n,
                    results.stream().mapToDouble(r -> r.reciprocalRank(k)).average().orElse(0),
                    results.stream().mapToDouble(r -> r.precision(k)).average().orElse(0),
                    results.stream().mapToInt(r -> r.chunksAt(k)).average().orElse(0),
                    results.stream().mapToLong(CaseResult::latencyMs).average().orElse(0),
                    results.stream().mapToInt(CaseResult::llmCalls).average().orElse(0),
                    results.stream().filter(CaseResult::degraded).count() / (double) n);
        }
    }

    /**
     * Outcome for one question.
     *
     * @param evidenceRanks 1-based rank of the first chunk containing each evidence string; null when not retrieved
     * @param retrieved     "documentId &gt; section" of every retrieved chunk, in order, for diagnosing failures
     * @param relevant      for every retrieved chunk: does it contain at least one evidence string
     * @param degraded      an LLM step failed and a fallback was used for this question
     */
    public record CaseResult(String id, String type, String question, String searchQuery,
                             List<Integer> evidenceRanks, List<String> retrieved, List<Boolean> relevant,
                             long latencyMs, int llmCalls, boolean degraded) {

        /** Number of chunks the prompt would get at depth {@code k}. */
        int chunksAt(int k) {
            return Math.min(k, retrieved.size());
        }

        boolean hit(int k) {
            return evidenceRanks.stream().anyMatch(rank -> rank != null && rank <= k);
        }

        boolean complete(int k) {
            return evidenceRanks.stream().allMatch(rank -> rank != null && rank <= k);
        }

        double recall(int k) {
            return evidenceRanks.stream().filter(rank -> rank != null && rank <= k).count()
                    / (double) evidenceRanks.size();
        }

        double reciprocalRank(int k) {
            return evidenceRanks.stream().filter(rank -> rank != null && rank <= k).mapToInt(Integer::intValue)
                    .min().stream().mapToDouble(rank -> 1.0 / rank).findFirst().orElse(0);
        }

        /** Share of the chunks at depth {@code k} that are relevant; 0 when the strategy returned no chunk. */
        double precision(int k) {
            int chunks = chunksAt(k);
            return chunks == 0 ? 0 : relevant.stream().limit(k).filter(Boolean::booleanValue).count() / (double) chunks;
        }
    }
}
