# Benchmark results: baseline

Generated 2026-12-05 19:30. 2 repetition(s) per strategy; values are mean ± standard deviation over repetitions. No degraded cases (no LLM fallbacks) in any run.

## Overall

| Strategy | k | Recall@k | Hit rate@k | Full recall@k | MRR | Precision@k | Chunks in prompt | Latency, ms | LLM calls |
|---|---|---|---|---|---|---|---|---|---|
| plain | 1 | 0.798 ± 0.000 | 0.865 ± 0.000 | 0.731 ± 0.000 | 0.865 ± 0.000 | 0.865 ± 0.000 | 1.00 ± 0.00 | 200 ± 185 | 0.0 ± 0.0 |
| plain | 3 | 0.971 ± 0.000 | 0.981 ± 0.000 | 0.962 ± 0.000 | 0.920 ± 0.000 | 0.372 ± 0.000 | 3.00 ± 0.00 | 200 ± 185 | 0.0 ± 0.0 |
| plain | 5 | 0.981 ± 0.000 | 0.981 ± 0.000 | 0.981 ± 0.000 | 0.920 ± 0.000 | 0.231 ± 0.000 | 5.00 ± 0.00 | 200 ± 185 | 0.0 ± 0.0 |
| rewrite | 1 | 0.846 ± 0.010 | 0.913 ± 0.010 | 0.779 ± 0.010 | 0.913 ± 0.010 | 0.913 ± 0.010 | 1.00 ± 0.00 | 1404 ± 76 | 1.0 ± 0.0 |
| rewrite | 3 | 0.990 ± 0.000 | 1.000 ± 0.000 | 0.981 ± 0.000 | 0.955 ± 0.006 | 0.378 ± 0.000 | 3.00 ± 0.00 | 1404 ± 76 | 1.0 ± 0.0 |
| rewrite | 5 | 1.000 ± 0.000 | 1.000 ± 0.000 | 1.000 ± 0.000 | 0.955 ± 0.006 | 0.233 ± 0.002 | 5.00 ± 0.00 | 1404 ± 76 | 1.0 ± 0.0 |

## Recall@1 by question type

| Type | plain | rewrite |
|---|---|---|
| direct | 1.000 ± 0.000 | 1.000 ± 0.000 |
| paraphrase | 0.583 ± 0.000 | 0.875 ± 0.042 |
| russian | 0.950 ± 0.000 | 0.950 ± 0.000 |
| ambiguous | 0.750 ± 0.000 | 0.750 ± 0.125 |
| multi-chunk | 0.625 ± 0.000 | 0.625 ± 0.000 |
| noisy | 1.000 ± 0.000 | 0.875 ± 0.000 |

## Recall@3 by question type

| Type | plain | rewrite |
|---|---|---|
| direct | 1.000 ± 0.000 | 1.000 ± 0.000 |
| paraphrase | 0.917 ± 0.000 | 1.000 ± 0.000 |
| russian | 1.000 ± 0.000 | 1.000 ± 0.000 |
| ambiguous | 1.000 ± 0.000 | 1.000 ± 0.000 |
| multi-chunk | 0.938 ± 0.000 | 0.938 ± 0.000 |
| noisy | 1.000 ± 0.000 | 1.000 ± 0.000 |

## Recall@5 by question type

| Type | plain | rewrite |
|---|---|---|
| direct | 1.000 ± 0.000 | 1.000 ± 0.000 |
| paraphrase | 0.917 ± 0.000 | 1.000 ± 0.000 |
| russian | 1.000 ± 0.000 | 1.000 ± 0.000 |
| ambiguous | 1.000 ± 0.000 | 1.000 ± 0.000 |
| multi-chunk | 1.000 ± 0.000 | 1.000 ± 0.000 |
| noisy | 1.000 ± 0.000 | 1.000 ± 0.000 |

## Precision@1 by question type

| Type | plain | rewrite |
|---|---|---|
| direct | 1.000 ± 0.000 | 1.000 ± 0.000 |
| paraphrase | 0.583 ± 0.000 | 0.875 ± 0.042 |
| russian | 1.000 ± 0.000 | 1.000 ± 0.000 |
| ambiguous | 0.750 ± 0.000 | 0.750 ± 0.125 |
| multi-chunk | 1.000 ± 0.000 | 1.000 ± 0.000 |
| noisy | 1.000 ± 0.000 | 0.875 ± 0.000 |

## Precision@3 by question type

| Type | plain | rewrite |
|---|---|---|
| direct | 0.389 ± 0.000 | 0.389 ± 0.000 |
| paraphrase | 0.306 ± 0.000 | 0.333 ± 0.000 |
| russian | 0.367 ± 0.000 | 0.367 ± 0.000 |
| ambiguous | 0.333 ± 0.000 | 0.333 ± 0.000 |
| multi-chunk | 0.542 ± 0.000 | 0.542 ± 0.000 |
| noisy | 0.333 ± 0.000 | 0.333 ± 0.000 |

## Precision@5 by question type

| Type | plain | rewrite |
|---|---|---|
| direct | 0.233 ± 0.000 | 0.233 ± 0.000 |
| paraphrase | 0.183 ± 0.000 | 0.200 ± 0.000 |
| russian | 0.220 ± 0.000 | 0.220 ± 0.000 |
| ambiguous | 0.225 ± 0.000 | 0.213 ± 0.013 |
| multi-chunk | 0.350 ± 0.000 | 0.350 ± 0.000 |
| noisy | 0.200 ± 0.000 | 0.200 ± 0.000 |
