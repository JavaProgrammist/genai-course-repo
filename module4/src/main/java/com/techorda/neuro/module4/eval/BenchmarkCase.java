package com.techorda.neuro.module4.eval;

import java.util.List;

/**
 * One benchmark question. The gold answer is described by <em>evidence</em> strings, not by chunk ids: a retrieved
 * chunk is relevant if its text contains an evidence string. This keeps the benchmark valid when chunking changes.
 *
 * @param type     kind of difficulty (direct, paraphrase, russian, ambiguous, multi-chunk, noisy)
 * @param evidence facts that must reach the prompt; more than one means the answer spans several chunks
 */
public record BenchmarkCase(String id, String type, String question, List<String> evidence) {

    public BenchmarkCase {
        if (evidence == null || evidence.isEmpty()) {
            throw new IllegalArgumentException("Benchmark case " + id + " has no evidence");
        }
        evidence = List.copyOf(evidence);
    }
}
