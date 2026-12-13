# Module 4 — Advanced RAG: Nimbus Handbook Assistant, improved

The Module 3 RAG assistant (see [`../module3/README.md`](../module3/README.md) for the base system: ingestion, hybrid search, UI, API),
with a measured improvement of its retrieval stage.

> **Full write-up with metrics, benchmark, iterations and conclusions: [`reports/REPORT.md`](reports/REPORT.md).**

**Result in one line:** context precision@5 (the share of relevant chunks in the prompt) went from **0.233 to 0.956 (+311 %)**
with recall@5 at 0.987 (baseline 1.000), an LLM re-ranker replacing the query-rewrite call (same cost and latency as before).

> **Demo video:** _TODO: paste the link here before submitting_

## What is new compared with Module 3

| Area | Change |
|---|---|
| Search stage | Pluggable strategies in `search/`: `plain`, `rewrite` (Module 3), `rerank`, **`plain-rerank` (default)**. Choose with `RAG_SEARCH_STRATEGY` / `rag.search.strategy`. |
| Re-ranking | `LlmReranker`: the LLM sees the question and 10 candidate chunks and returns the numbers of the chunks the answer needs. Falls back to the first-stage order on failure (flagged `degraded`). |
| Benchmark | `eval/`: 52 questions in 6 types (`data/eval/benchmark.json`), gold answers as evidence strings, metrics recall, hit rate, MRR, **context precision**, prompt size, LLM calls, latency. |
| Automation | `POST /api/admin/benchmark?strategy=&maxK=&pauseMs=`, `GET /api/admin/strategies`, `scripts/run-benchmark.ps1` (repetitions, tables, aborts on rate-limit fallbacks). |
| Embedding cache | `CachingEmbeddingClient`: identical query texts are embedded once (saves API calls and rate limit). |
| Isolation | Own database container `module4-rag-db` on port **5434** (Module 3 uses 5433); package `com.techorda.neuro.module4`. |

## Run

Prerequisites as in Module 3: JDK 17+, Maven, Docker, a Gemini API key in `.env` (copy `.env.example`; `.env` is git-ignored).

```powershell
cd module4
docker compose up -d db
mvn spring-boot:run
```

In another terminal:

```powershell
Invoke-RestMethod -Method Post http://127.0.0.1:8080/api/admin/ingest                     # index data/handbook
Invoke-RestMethod http://127.0.0.1:8080/api/admin/strategies                              # plain, plain-rerank, rerank, rewrite
.\scripts\run-benchmark.ps1 -Label demo -Strategies rewrite,plain-rerank -Repeats 1 -PauseMs 4000
```

The UI is at <http://127.0.0.1:8080>. A free Gemini key has request limits: keep `-PauseMs` at 3000–7000 and use one repetition for a quick check.
If a run hits a rate limit, the script stops instead of reporting distorted numbers.

**Windows note:** `curl` can corrupt non-ASCII text (for example Russian) passed on the command line. Use `Invoke-RestMethod` or send the JSON from a UTF-8 file
(`curl --data-binary @question.json`).

## Tests

```powershell
mvn test        # 134 tests; the integration test uses Testcontainers (Docker) and offline fake models
```

Covered: metrics arithmetic (recall, MRR, precision at k = 1, 3, 5), degraded-case accounting, pacing, evidence validity of the benchmark file against the real
chunks, the re-ranker (parsing, limits, fallbacks, prompt-injection guard), all four strategies, the embedding cache, and the REST API.
