# Benchmark results: iteration1-rerank

Generated 2026-12-12 18:25. 3 repetition(s) per strategy; values are mean ± standard deviation over repetitions. No degraded cases (no LLM fallbacks) in any run.

## Overall

| Strategy | k | Recall@k | Hit rate@k | Full recall@k | MRR | Precision@k | Chunks in prompt | Latency, ms | LLM calls |
|---|---|---|---|---|---|---|---|---|---|
| rerank | 1 | 0.888 ± 0.009 | 0.955 ± 0.009 | 0.821 ± 0.009 | 0.955 ± 0.009 | 0.955 ± 0.009 | 1.00 ± 0.00 | 2161 ± 345 | 2.0 ± 0.0 |
| rerank | 3 | 1.000 ± 0.000 | 1.000 ± 0.000 | 1.000 ± 0.000 | 0.978 ± 0.005 | 0.953 ± 0.008 | 1.24 ± 0.02 | 2161 ± 345 | 2.0 ± 0.0 |
| rerank | 5 | 1.000 ± 0.000 | 1.000 ± 0.000 | 1.000 ± 0.000 | 0.978 ± 0.005 | 0.953 ± 0.008 | 1.24 ± 0.02 | 2161 ± 345 | 2.0 ± 0.0 |

## Recall@1 by question type

| Type | rerank |
|---|---|
| direct | 0.944 ± 0.079 |
| paraphrase | 0.917 ± 0.000 |
| russian | 0.950 ± 0.000 |
| ambiguous | 0.958 ± 0.059 |
| multi-chunk | 0.625 ± 0.000 |
| noisy | 0.917 ± 0.059 |

## Recall@3 by question type

| Type | rerank |
|---|---|
| direct | 1.000 ± 0.000 |
| paraphrase | 1.000 ± 0.000 |
| russian | 1.000 ± 0.000 |
| ambiguous | 1.000 ± 0.000 |
| multi-chunk | 1.000 ± 0.000 |
| noisy | 1.000 ± 0.000 |

## Recall@5 by question type

| Type | rerank |
|---|---|
| direct | 1.000 ± 0.000 |
| paraphrase | 1.000 ± 0.000 |
| russian | 1.000 ± 0.000 |
| ambiguous | 1.000 ± 0.000 |
| multi-chunk | 1.000 ± 0.000 |
| noisy | 1.000 ± 0.000 |

## Precision@1 by question type

| Type | rerank |
|---|---|
| direct | 0.944 ± 0.079 |
| paraphrase | 0.917 ± 0.000 |
| russian | 1.000 ± 0.000 |
| ambiguous | 0.958 ± 0.059 |
| multi-chunk | 1.000 ± 0.000 |
| noisy | 0.917 ± 0.059 |

## Precision@3 by question type

| Type | rerank |
|---|---|
| direct | 0.926 ± 0.013 |
| paraphrase | 0.931 ± 0.020 |
| russian | 1.000 ± 0.000 |
| ambiguous | 0.938 ± 0.000 |
| multi-chunk | 0.958 ± 0.000 |
| noisy | 0.958 ± 0.029 |

## Precision@5 by question type

| Type | rerank |
|---|---|
| direct | 0.926 ± 0.013 |
| paraphrase | 0.931 ± 0.020 |
| russian | 1.000 ± 0.000 |
| ambiguous | 0.938 ± 0.000 |
| multi-chunk | 0.958 ± 0.000 |
| noisy | 0.958 ± 0.029 |
