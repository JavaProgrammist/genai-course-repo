# Benchmark results: iteration2-plain-rerank

Generated 2026-12-05 19:56. 2 repetition(s) per strategy; values are mean ± standard deviation over repetitions. No degraded cases (no LLM fallbacks) in any run.

## Overall

| Strategy | k | Recall@k | Hit rate@k | Full recall@k | MRR | Precision@k | Chunks in prompt | Latency, ms | LLM calls |
|---|---|---|---|---|---|---|---|---|---|
| plain-rerank | 1 | 0.894 ± 0.000 | 0.962 ± 0.000 | 0.827 ± 0.000 | 0.962 ± 0.000 | 0.962 ± 0.000 | 1.00 ± 0.00 | 1458 ± 165 | 1.0 ± 0.0 |
| plain-rerank | 3 | 0.990 ± 0.010 | 0.990 ± 0.010 | 0.990 ± 0.010 | 0.976 ± 0.005 | 0.965 ± 0.006 | 1.20 ± 0.01 | 1458 ± 165 | 1.0 ± 0.0 |
| plain-rerank | 5 | 0.990 ± 0.010 | 0.990 ± 0.010 | 0.990 ± 0.010 | 0.976 ± 0.005 | 0.965 ± 0.006 | 1.20 ± 0.01 | 1458 ± 165 | 1.0 ± 0.0 |

## Recall@1 by question type

| Type | plain-rerank |
|---|---|
| direct | 1.000 ± 0.000 |
| paraphrase | 0.917 ± 0.000 |
| russian | 0.950 ± 0.000 |
| ambiguous | 0.875 ± 0.000 |
| multi-chunk | 0.625 ± 0.000 |
| noisy | 1.000 ± 0.000 |

## Recall@3 by question type

| Type | plain-rerank |
|---|---|
| direct | 1.000 ± 0.000 |
| paraphrase | 0.958 ± 0.042 |
| russian | 1.000 ± 0.000 |
| ambiguous | 1.000 ± 0.000 |
| multi-chunk | 1.000 ± 0.000 |
| noisy | 1.000 ± 0.000 |

## Recall@5 by question type

| Type | plain-rerank |
|---|---|
| direct | 1.000 ± 0.000 |
| paraphrase | 0.958 ± 0.042 |
| russian | 1.000 ± 0.000 |
| ambiguous | 1.000 ± 0.000 |
| multi-chunk | 1.000 ± 0.000 |
| noisy | 1.000 ± 0.000 |

## Precision@1 by question type

| Type | plain-rerank |
|---|---|
| direct | 1.000 ± 0.000 |
| paraphrase | 0.917 ± 0.000 |
| russian | 1.000 ± 0.000 |
| ambiguous | 0.875 ± 0.000 |
| multi-chunk | 1.000 ± 0.000 |
| noisy | 1.000 ± 0.000 |

## Precision@3 by question type

| Type | plain-rerank |
|---|---|
| direct | 0.931 ± 0.014 |
| paraphrase | 0.938 ± 0.021 |
| russian | 1.000 ± 0.000 |
| ambiguous | 0.938 ± 0.000 |
| multi-chunk | 0.979 ± 0.021 |
| noisy | 1.000 ± 0.000 |

## Precision@5 by question type

| Type | plain-rerank |
|---|---|
| direct | 0.931 ± 0.014 |
| paraphrase | 0.938 ± 0.021 |
| russian | 1.000 ± 0.000 |
| ambiguous | 0.938 ± 0.000 |
| multi-chunk | 0.979 ± 0.021 |
| noisy | 1.000 ± 0.000 |
