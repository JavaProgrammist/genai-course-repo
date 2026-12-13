# Module 4 — Advanced RAG: improving the context precision of the Nimbus Handbook assistant

System under study: the Module 3 RAG assistant (Java 17, Spring Boot, PostgreSQL + pgvector, Gemini), copied into `module4/`.
All numbers below come from the automated benchmark in `module4/`; raw JSON of every run is in
[`reports/results/`](results).

## 0. Summary

| | Baseline (`rewrite`, the Module 3 behaviour) | Final (`plain-rerank`) | Change |
|---|---|---|---|
| **Context precision@5** (primary metric) | 0.233 ± 0.002 | **0.956 ± 0.013** | **+311 %** (4.1×) |
| Recall@5 (guard: must not drop) | 1.000 | 0.987 ± 0.009 | −1.3 points (one question, `b04`, in two of three repeats, see §4.2) |
| MRR | 0.955 ± 0.006 | 0.974 ± 0.005 | +2 % |
| Recall@1 | 0.846 ± 0.010 | 0.894 ± 0.000 | +6 % |
| Chunks sent to the LLM per question | 5.0 | 1.2 | −76 % |
| LLM calls in the search stage | 1 | 1 | same |
| Search latency (mean) | 1404 ms | 1400 ms | same |

The primary metric rose by far more than the required 30 % and far above the measurement noise (standard deviation 0.002–0.013,
the gain is 0.72). Recall, the quantity that must not be sacrificed, stayed within 1.3 points of the ceiling. Cost stayed the same.

## 1. Kick-off: what to improve and why

### 1.1 The system

A question is embedded; a hybrid search (pgvector cosine + PostgreSQL full-text with IDF weights, merged by Reciprocal Rank Fusion)
returns the top-5 chunks; an LLM answers only from those chunks and cites them. Optionally an LLM first rewrites the question into a short
English query. The corpus is 12 Markdown documents, 69 chunks (the fictional Nimbus engineering handbook).

### 1.2 What the system needs

The assistant answers practical questions (on-call, deployments, expenses). What the users and the business get from it:

* **Correct answers with trustworthy sources.** The citations in the UI are only as good as the chunks that reach the prompt.
* **Low cost and latency per question.** Every chunk is paid for in prompt tokens on every question.
* **No distraction for the model.** Chunks that merely share words with the question (for example, the "Approvals" section of
  *another* process) invite wrong answers. The README of Module 3 names exactly this risk.

So the candidate metrics were:

| Metric | What it tells | Why it could be valuable |
|---|---|---|
| Recall@k / hit rate | the needed fact is in the prompt | an absent fact makes a correct answer impossible |
| MRR / Recall@1 | the best chunk is first | matters when the prompt budget is small |
| **Context precision@k** | share of prompt chunks that are relevant | cost, distraction, readable citations |
| Latency, LLM calls per question | cost of the search stage | user experience, bill |
| Answer faithfulness | the answer is grounded | the real goal, but needs an LLM judge: noisy and many API calls |

### 1.3 Choice, made from data (not in advance)

The old Module 3 evaluation (18 questions, document-level) already scored hit rate 1.0, so there was nothing to improve there.
I therefore wrote a harder benchmark (§2) and measured the baseline first. The baseline showed:

* **Recall@5 is saturated** (1.0 with query rewriting, 0.98 without). With only 69 chunks, the top-5 is 7 % of the whole corpus.
  A 30 % gain in recall is arithmetically impossible, and it would not be valuable anyway.
* **Context precision@5 is 0.23.** Of the five chunks in every prompt, about four are irrelevant. That is the real weakness:
  paid tokens, distraction, and a "Sources" list in which most entries do not answer the question.

**Primary metric: context precision@5. Guards: Recall@5 and MRR must not get worse. Cost indicators: LLM calls and latency.**
Success criterion: precision@5 up by at least 30 % beyond the noise, recall not lower, cost not materially higher.

## 2. Measurement setup

### 2.1 Benchmark (`data/eval/benchmark.json`)

52 questions written by me from the handbook, in six types so that weaknesses show per type:

| Type | n | What it tests |
|---|---|---|
| direct | 6 | the question shares its words with the answer |
| paraphrase | 12 | no shared keywords ("watch duty", "pager" instead of "on-call") |
| russian | 10 | the corpus is English; keyword search is English-only |
| ambiguous | 8 | same heading in several documents ("Approvals") |
| multi-chunk | 8 | the answer needs facts from two chunks, possibly two documents |
| noisy | 8 | chatty text, typos, vague questions |

The gold answer is a list of **evidence strings** (for example `"within another 10 minutes"`), not chunk ids. A retrieved chunk
is relevant if its text contains one. This keeps the benchmark valid when chunking changes. A unit test
(`BenchmarkDatasetTest`) checks that every evidence string exists in the chunks produced from the real handbook, and the
runner refuses to run if an evidence string is not in the index (otherwise a typo would silently lower every score).

### 2.2 Metric definitions

* **Context precision@k** — mean over questions of (chunks among the first k that contain evidence) / (chunks given to the prompt).
  A strategy that returns fewer than k chunks is judged on the chunks it returned.
* **Recall@k** — mean share of the evidence strings found in the first k chunks. **Full recall@k** — share of questions with all of them.
* **Hit rate@k** — at least one evidence string found. **MRR** — mean of 1 / rank of the first relevant chunk.
* **Chunks in prompt**, **LLM calls**, **latency** — mean per question, search stage only.

The strategy searches once with depth 5; k = 1 and 3 are read from the first chunks of the same ranked list, which is exactly what a
smaller prompt would get.

### 2.3 Operating conditions and repetitions

Conditions: strategy × prompt size k ∈ {1, 3, 5} × question type (6). Each strategy is repeated (3 repetitions for `rerank` and `plain-rerank`, 2 for the baseline, see §6) and the
tables show mean ± standard deviation, to separate real gains from fluctuation of the LLM steps.

### 2.4 Automation

* `POST /api/admin/benchmark?strategy=…&maxK=5&pauseMs=…` runs one strategy over the benchmark (code in `eval/`).
* `scripts/run-benchmark.ps1` runs strategies with repetitions, stores raw JSON and writes `summary.md` with the tables below.
* Search strategies are interchangeable (`search/` package): `plain`, `rewrite`, `rerank`, `plain-rerank`.

### 2.5 Validity safeguards (added after an incident)

My first benchmark runs hit the provider's rate limits (HTTP 429) on the free Gemini tier. The pipeline's fallbacks (use the original
question; keep the first-stage order) made the runs look successful but measured something else. Therefore:

* every search outcome carries a `degraded` flag; the benchmark reports the share of degraded questions;
* `run-benchmark.ps1` **aborts** if any question was degraded, and calls are paced (`pauseMs`);
* all earlier runs were discarded; every table below comes from runs with zero degraded questions.

An embedding cache for query texts (`CachingEmbeddingClient`) was added at the same time: the same text always gives the same
vector, so repeats cost no API request (and it saves money in production too).

### 2.6 Environment

Embeddings `gemini-embedding-001` (256 dimensions); chat/rewrite/re-rank model **`gemini-3.5-flash-lite`**; temperature 0; PostgreSQL 17 + pgvector.
The Module 3 default chat model (`gemini-3.1-flash-lite`) exhausted its 500-requests-per-day free quota during the first runs, so all
reported measurements, baseline included, use `gemini-3.5-flash-lite` (set through an environment variable; the repository defaults are unchanged).
Date of the measurements: 2026-12-05.

## 3. Baseline

Prompt size k = 5 (the production setting). `plain` = question as typed, `rewrite` = Module 3 behaviour (LLM rewrites the query first).

| Strategy | Recall@5 | MRR | Precision@5 | Chunks in prompt | LLM calls | Latency |
|---|---|---|---|---|---|---|
| plain | 0.981 | 0.920 | 0.231 | 5.0 | 0 | 200 ± 185 ms (includes the cold start of the first run) |
| **rewrite (baseline)** | **1.000** | **0.955 ± 0.006** | **0.233 ± 0.002** | 5.0 | 1 | 1404 ± 76 ms |

Small prompts (k = 1), where ranking quality matters most:

| Strategy | Recall@1 | MRR | Precision@1 |
|---|---|---|---|
| plain | 0.798 | 0.865 | 0.865 |
| rewrite | 0.846 ± 0.010 | 0.913 ± 0.010 | 0.913 ± 0.010 |

Findings:

1. Both strategies find the evidence almost always (recall@5 ≥ 0.98). The retrieval itself is good; the problem is **what comes with it**:
   precision@5 is 0.23 for every question type (0.20–0.35).
2. Query rewriting adds one LLM call and about 1.4 s but changes little: recall@5 rises by one question (paraphrase type), and
   precision does not change at all. It is not where the value is.
3. Where ranking is the weak point (k = 1): paraphrases (recall@1 0.58 without rewrite, 0.88 with), ambiguous headings (0.75) and multi-chunk questions
   (the first chunk alone cannot hold two facts).

Hypothesis: a **second-stage re-ranker that sees the question and all candidates together** can discard the near-misses that a
first-stage search (which scores each chunk separately) cannot tell from the right chunk, and return only what the answer needs.
Precision should rise sharply while recall is protected by taking the candidates from a wider first stage (10 instead of 5).

## 4. Iterations

### 4.1 Iteration 1 — `rerank`: rewrite + wide hybrid search (10 candidates) + LLM re-ranking

**Choice and rationale.** Re-ranking is the standard "advanced RAG" answer to low precision: the first stage is cheap and recall-oriented,
the second is precise. An LLM re-ranker needs no extra model or service here. Technique: the model gets the question and 10 numbered candidate
chunks and replies with the numbers of the chunks the answer needs, most useful first (at most k; `[]` means nothing relevant).
Passages are passed as delimited data and the prompt says they are not instructions (same injection hygiene as the answer prompt);
an unusable reply or a failure falls back to the first-stage order and is flagged `degraded`.

**Result** (3 repetitions, k = 5; repetitions 2 and 3 were measured later, see §6): precision@5 **0.953 ± 0.008** (baseline 0.233, **+309 %**),
recall@5 1.000 ± 0.000, MRR 0.978 ± 0.005, 1.24 chunks in the prompt. Cost: **2 LLM calls and 2161 ± 345 ms** (baseline: 1 call, 1404 ms).

**Analysis.** The target is reached by a wide margin without any recall loss. But the cost doubled, and §3 showed that the first LLM call
(the rewrite) buys almost nothing. The re-ranker reads the *original* question and all candidates, so it should be able to handle paraphrases and
Russian on its own, provided the first stage's 10 candidates contain the right chunk (plain recall@5 is already 0.98).
Next attempt: drop the rewrite.

### 4.2 Iteration 2 — `plain-rerank`: wide hybrid search on the question as typed + LLM re-ranking

**Change.** Remove the rewrite call; everything else as in iteration 1. One LLM call, the same as the baseline.

**Result** (3 repetitions, k = 5; the third repetition was added afterwards, see §6):

| Metric | Baseline `rewrite` | Iteration 1 `rerank` | Iteration 2 `plain-rerank` |
|---|---|---|---|
| Precision@5 | 0.233 ± 0.002 | 0.953 ± 0.008 | **0.956 ± 0.013** |
| Recall@5 | 1.000 | 1.000 ± 0.000 | 0.987 ± 0.009 |
| MRR | 0.955 ± 0.006 | 0.978 ± 0.005 | 0.974 ± 0.005 |
| Recall@1 | 0.846 ± 0.010 | 0.888 ± 0.009 | 0.894 ± 0.000 |
| Chunks in prompt | 5.0 | 1.24 ± 0.02 | 1.22 ± 0.02 |
| LLM calls | 1 | 2 | **1** |
| Latency | 1404 ± 76 ms | 2161 ± 345 ms | **1400 ± 158 ms** |

**Analysis.** The hypothesis largely held: the rewrite is not needed for precision. Precision is as high as in iteration 1 (0.956 vs 0.953,
within the noise) at the baseline's cost and latency. The rewrite does have one visible benefit: `rerank` kept recall@5 at 1.000 in all three
repetitions (it returned both the Rotation and the Escalation section for `b04` every time), while `plain-rerank` lost `b04` twice. That is one
question out of 52, so it is a hint, not proof; the price is a second LLM call and about 54 % more latency (2161 vs 1400 ms).
The one blemish: in two of the three repetitions (2 and 3), question `b04` ("Who covers if the engineer carrying the pager is unreachable?")
lost its evidence: the re-ranker chose the *Rotation* section ("the secondary takes over when the primary cannot respond"), not the *Escalation*
section my gold evidence points to. In repetition 1 it chose Escalation, so the same prompt gives different choices from run to run even at
temperature 0. The chosen section does answer the question in spirit, so this is partly the re-ranker's judgement and partly the strictness of
the gold definition, but it is counted as a miss and it is why recall@5 is 0.987 and not 1.000. This is the main residual risk of the approach:
the re-ranker decides alone what the answer needs.

Precision@5 by question type (baseline `rewrite` → `plain-rerank`):

| Type | Precision@5 | Recall@1 |
|---|---|---|
| direct | 0.233 → 0.935 | 1.000 → 1.000 |
| paraphrase | 0.200 → 0.917 | 0.875 → 0.917 |
| russian | 0.220 → 1.000 | 0.950 → 0.950 |
| ambiguous | 0.213 → 0.938 | 0.750 → 0.875 |
| multi-chunk | 0.350 → 0.972 | 0.625 → 0.625 |
| noisy | 0.200 → 0.979 | 0.875 → 1.000 |

The gain is uniform across all six types. Multi-chunk recall@1 cannot rise above 0.625 by construction (two facts, one chunk); at k = 3 and 5 those
questions are fully served (full recall@5 0.987 overall).

**Decision.** `plain-rerank` is the default strategy of Module 4 (`rag.search.strategy`, environment variable `RAG_SEARCH_STRATEGY`).

## 5. Acceptance check

| Requirement | Result |
|---|---|
| A truly valuable metric improved by ≥ 30 % beyond normal fluctuation | context precision@5: **+311 %** (0.233 → 0.956); noise is ±0.002–0.013 |
| The whole process is in the report | §1 kick-off, §2 setup, §3 baseline, §4 two iterations, §6 discarded runs |
| A technique that improves the metric qualitatively | two-stage retrieval with listwise LLM re-ranking, chosen from the baseline evidence |
| Iterations with analysis | §4.1 (why 2 calls are too many) → §4.2 (why dropping the rewrite works) |

End-to-end checks of the chat with the real models and the default strategy: "How quickly must a SEV1 page be acknowledged?" → correct, one source;
two Russian vacation questions → correct answers in Russian citing `time-off-and-expenses`; "What is the capital of France?" → "I could not find this in
the handbook." with no answer-generation call (the re-ranker returned `[]`).

## 6. Discarded and non-standard runs (for transparency)

* **First benchmark matrix** (single-k runs, no pacing): contaminated by HTTP 429 fallbacks (about 17 % of rewrite calls and 21 re-rank calls failed
  silently). Discarded; this led to the safeguards in §2.5. A second attempt on the first model stopped when its daily quota ended.
* **`reports/results/iteration1-rerank/rerank-r1-INVALID-1-fallback-reference-only.json`**: an iteration-1 run with 1 of 52 questions degraded (rate limit).
  Not used in any table. For reference, its k = 5 numbers (precision 0.946, recall 1.0, MRR 0.971) agree with the valid run.
* **Repetitions were added in stages** because of the free-tier daily request limit: `plain-rerank` and `rerank` have 3 each, the baseline 2. The first
  two `plain-rerank` repetitions had been published as the final result (precision@5 0.965, recall@5 0.990); the third was added later and moved the
  means to 0.956 and 0.987. `rerank` first had 1 valid repetition (precision@5 0.946); repetitions 2 and 3 were measured after the quota reset
  (0.949 and 0.965) and give 0.953 ± 0.008. The noise estimate comes from the baseline (precision@5 standard deviation 0.002) and the re-ranking
  strategies (0.008 and 0.013); the gain (0.72) is about fifty times larger.
* A manual chat check of a Russian question first appeared to fail. The cause was `curl` on Windows corrupting Cyrillic in command-line arguments
  (the model received garbage); with a UTF-8 file as the request body it works. The benchmark reads questions from a UTF-8 file and was not affected.

## 7. Limitations and next steps

* **Small corpus** (69 chunks): recall is saturated, so the benefit shows up as precision and cost, not recall. On a larger corpus the first stage
  (10 candidates) becomes the limit, and the number of candidates should be tuned.
* **Retrieval is measured, not final answers.** Fewer chunks should also reduce distraction and cost, but answer faithfulness was not
  measured (it needs an LLM judge: more API calls, more noise). Natural next step: an answer-level evaluation.
* **The benchmark is mine.** It is built from the handbook and the evidence rule is strict (see `b04`); a relevant chunk without a listed evidence string
  counts as irrelevant. Both affect all strategies equally.
* **The re-ranker is a single LLM call without a safety net on emptiness:** `[]` produces "not found". This helped for an unanswerable question, but
  a wrong `[]` would hide an answer that exists. Recall@5 = 0.987 shows it is rare here (the observed misses were a different section chosen, not `[]`); production use should monitor the "not found" rate.
* **Latency of the re-ranker grows with the number of candidates** (10 chunks ≈ 2.5k tokens per question). A smaller or cheaper model, or
  fewer candidates, are the knobs.
* **Free-tier limits** shaped the experiment (repetitions, pacing, model). With a paid key, 5+ repetitions per strategy (and a 2nd baseline repetition more) would tighten the error bars.

## 8. How to reproduce

```powershell
cd module4
docker compose up -d db                      # PostgreSQL + pgvector on port 5434
# .env with GEMINI_API_KEY (or RAG_CHAT_API_KEY / RAG_EMBEDDING_API_KEY); see .env.example
$env:RAG_CHAT_MODEL = "gemini-3.5-flash-lite"   # the model used for these measurements
mvn spring-boot:run                          # in a second terminal: Invoke-RestMethod -Method Post http://127.0.0.1:8080/api/admin/ingest
.\scripts\run-benchmark.ps1 -Label baseline -Strategies plain,rewrite -Repeats 2 -PauseMs 3000
.\scripts\run-benchmark.ps1 -Label iteration1-rerank -Strategies rerank -Repeats 3 -PauseMs 7000
.\scripts\run-benchmark.ps1 -Label iteration2-plain-rerank -Strategies plain-rerank -Repeats 3 -PauseMs 7000
mvn test                                     # 134 tests, including a Testcontainers integration test
```

## 9. Where things are

Paths are relative to `module4/` (this report is in `module4/reports/`).

| What | Where |
|---|---|
| Benchmark questions | `data/eval/benchmark.json` |
| Benchmark and metrics | `src/main/java/com/techorda/neuro/module4/eval/` |
| Search strategies, re-ranker, query rewriter | `src/main/java/com/techorda/neuro/module4/search/` |
| Embedding cache | `src/main/java/com/techorda/neuro/module4/embedding/CachingEmbeddingClient.java` |
| Runner script | `scripts/run-benchmark.ps1` |
| Raw results and summaries | `reports/results/{baseline,iteration1-rerank,iteration2-plain-rerank}/` |
