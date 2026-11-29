# Module 3 — RAG-based AI system: Nimbus Engineering Handbook Assistant

A question-answering assistant for the (fictional) engineering handbook of the company **Nimbus**. You ask in natural
language ("How quickly must a SEV1 page be acknowledged?"), the system finds the relevant handbook sections in a
vector database and gives them to an LLM, which answers **only from those sections and cites them** (`[1]`, `[2]`).

> **Demo video (1–3 min):** _TODO: paste the link here before submitting_
>
> **Documentation** (English / Русский):
> how it works, step by step — [HOW_IT_WORKS](docs/en/HOW_IT_WORKS.en.md) / [HOW_IT_WORKS.ru](docs/ru/HOW_IT_WORKS.ru.md);
> how to run and troubleshoot — [RUN_GUIDE](docs/en/RUN_GUIDE.en.md) / [RUN_GUIDE.ru](docs/ru/RUN_GUIDE.ru.md);
> scenarios and call chains in the code — [CALL_CHAINS](docs/en/CALL_CHAINS.en.md) / [CALL_CHAINS.ru](docs/ru/CALL_CHAINS.ru.md)

Java 17 · Spring Boot 3.5 · PostgreSQL 17 + pgvector · Google Gemini (or any OpenAI-compatible API) · plain HTML UI

---

## 1. Main idea

LLMs do not know the internal rules of a company (on-call rotation, deployment windows, runbooks, HR limits), and
pasting the whole handbook into every prompt is slow, expensive and unreliable (the model loses focus in long context,
and cannot point to a source). **RAG** solves this: keep the documents in a searchable store, retrieve only the few
relevant pieces for each question, and let the LLM write the answer from them, with citations.

The handbook is invented on purpose: the plain model cannot know "150,000 KZT on-call stipend" or "rollback at 2% error rate",
so the difference between the plain LLM and the RAG answer is visible in the UI (checkbox **Compare with the plain LLM**).

## 2. Concepts used (from the course presentation)

| Concept | How it is applied here |
|---|---|
| **Structure-aware chunking** | Markdown is split by headings; every chunk keeps its breadcrumb (`Deployment Process > Approvals`), so "Approvals" of deployments, expenses and migrations are never mixed up. Paragraphs and code blocks stay whole; long paragraphs are split by sentence; a short tail is repeated as overlap. |
| **Metadata** | Every document has YAML front matter (`id`, `title`, `category`, `owner`, `version`, `updated`, `tags`). `category` is a search filter in the UI; `version` is shown in citations. |
| **Hybrid search** | Vector search (cosine, HNSW index) **and** keyword search (PostgreSQL full-text, IDF-weighted) run for each question; results are merged with **Reciprocal Rank Fusion**. Keyword search finds exact terms that embeddings blur (`SEV1`, `payment-api`, `99.9%`). |
| **Query pre-processing** | Optional LLM step rewrites the question into a short English search query (drops greetings, translates), as in the "Step-back" slide. If it fails, the original question is used. |
| **Citations, no "black box"** | The prompt requires `[n]` citations; the UI lists the sources with section path, version, vector rank, keyword rank and fused score. |
| **Grounding and "I don't know"** | The model must answer only from the documents; otherwise it replies _"I could not find this in the handbook."_ If nothing is retrieved, the LLM is not even called. |
| **Prompt-injection hygiene** | Documents are passed as delimited data (`<documents>`); the system prompt says they are not instructions; a document cannot close the block; the model has no tools to abuse. |
| **Evaluation set** | `data/eval/questions.json` (18 questions with the document that holds the answer) + `POST /api/admin/evaluate` → hit rate and MRR of retrieval. |
| **Versioning of components** | Each stored vector records its embedding model; changing the model triggers re-embedding. Prompts and settings are in git. |
| **Idempotent ingestion** | Re-running ingestion embeds only new or changed chunks and removes deleted ones. |

## 3. How it works

```
                      ┌───────────────────────── ingestion (once, repeatable) ─────────────────────────┐
 data/handbook/*.md → │ parse front matter → chunk by headings → embed chunks (model) → upsert in DB     │
                      └──────────────────────────────────────────────────────┬─────────────────────────┘
                                                                              ▼
 Browser UI ──question──▶ REST /api/chat ──▶ (rewrite query, LLM) ──▶ embed query (model)
                                                                              │
                          ┌────────────── PostgreSQL + pgvector ◀─────────────┤
                          │  vector search (HNSW, cosine)   top 20            │
                          │  keyword search (GIN, IDF)      top 20            │
                          └───────────────┬───────────────────────────────────┘
                                          ▼  Reciprocal Rank Fusion → top 5 chunks
                         prompt = rules + 5 documents + ORIGINAL question ──▶ LLM ──▶ answer with [n]
                                          ▼
                         UI: answer, plain-LLM answer (optional), sources with scores and timings
```

Package layout (`com.techorda.neuro.module3`):

| Package | Responsibility |
|---|---|
| `llm`, `embedding` | Clients for the models: `LlmClient`, `EmbeddingClient`, HTTP caller with retry/back-off, OpenAI/Azure URL and auth handling |
| `ingestion` | Front-matter parser, `MarkdownChunker`, `IngestionService` (idempotent), optional run on startup |
| `store` | `KnowledgeBaseRepository` (JDBC, pgvector, full-text) |
| `retrieval` | `HybridRetriever`, `RankFusion` (RRF) |
| `rag` | `RagService` (pipeline), `PromptBuilder` |
| `eval` | `RetrievalEvaluator` (hit rate, MRR) |
| `web` | REST controllers, error mapping (RFC 9457 problem responses) |
| `config` | Typed, validated settings (`RagProperties`), client wiring |

## 4. Dataset concept

* **What:** 12 Markdown documents of the fictional "Nimbus Engineering Handbook" (~70 chunks), written for this task with LLM help and
  reviewed by hand. Real company data cannot be published; invented rules guarantee the base model has never seen them.
* **Why representative:** six categories and several document types — policies (on-call, incident response, deployment), engineering
  standards (code review, Java, migrations), security, operations, **runbooks with shell commands**, and HR rules with numbers and tables.
  Headings such as "Approvals" repeat across documents on purpose, to test structure-aware chunking; numbers, limits and identifiers
  test exact-term retrieval.
* **Well annotated:** each file starts with front matter:

  ```yaml
  ---
  id: deployment-process        # stable id, used in citations and in the evaluation set
  title: Deployment Process
  category: process             # process | engineering | security | operations | runbook | hr
  owner: Delivery Platform Team
  version: "3.2"
  updated: 2026-03-04
  tags: [deployment, release, canary, rollback, freeze]
  ---
  ```

| Category | Documents |
|---|---|
| process | `oncall-policy`, `incident-response`, `deployment-process` |
| engineering | `code-review-guidelines`, `java-coding-standards`, `database-migrations` |
| security | `secrets-management` |
| operations | `observability-logging` |
| runbook | `runbook-payment-service`, `runbook-kafka-consumer-lag` |
| hr | `new-hire-onboarding`, `time-off-and-expenses` |

To use another dataset, put `.md` files with the same front matter into `data/handbook/` and re-index.

## 5. System technical details

| Part | Choice |
|---|---|
| Language / framework | Java 17, Spring Boot 3.5 (REST, validation, Actuator health), Maven |
| Vector DB | **PostgreSQL 17 + pgvector** in Docker (`pgvector/pgvector:pg17`), port 5433; schema by Flyway (`V1__create_knowledge_base.sql`) |
| Why pgvector | One free database gives vectors (HNSW), full-text search and SQL metadata filters, so hybrid search needs no second system; fits the "one database" advice for small data sets |
| Embeddings | Gemini `gemini-embedding-001`, **256 dimensions** (configurable); client sends batches of 16 |
| LLM | Gemini `gemini-3.1-flash-lite`, temperature 0 (any chat model of the provider works) |
| API styles | `openai` (Gemini, OpenAI, Groq, Ollama…; the default) and `azure` (Azure OpenAI style): switch with environment variables, no code change |
| Keyword search | `to_tsvector('english')` + GIN index; the score is the sum of IDF weights of the query words found in the chunk (see ADR 0001) |
| Fusion | Reciprocal Rank Fusion, `k = 60`, 20 candidates per search, top 5 to the LLM |
| Reliability | Retries with exponential back-off on HTTP 429/5xx and network errors (4 attempts); clear errors for missing key/wrong vector size; upstream failures → HTTP 502 |
| Security | Key only in `.env` (git-ignored) or environment; never logged (`toString` masks it); SQL fully parameterised; input validated (≤ 1000 chars); server listens on `127.0.0.1` only |
| UI | One static page (`src/main/resources/static/index.html`), no framework; model output is inserted as text, never as HTML |

### REST API

| Method and path | Purpose |
|---|---|
| `POST /api/chat` | `{"question": "...", "category": null, "compare": false}` → answer, search query, sources, timings, models |
| `POST /api/admin/ingest` | Index/re-index `data/handbook` (idempotent) |
| `POST /api/admin/evaluate?k=5` | Retrieval hit rate and MRR on `data/eval/questions.json` |
| `GET /api/status`, `GET /api/categories` | Indexed counts, models, categories |
| `GET /actuator/health` | Health |

### Configuration

Defaults are in `src/main/resources/application.yml`; override with environment variables or `.env` (see `.env.example`):

| Variable | Default | Meaning |
|---|---|---|
| `GEMINI_API_KEY` | – | **Required.** Gemini API key, used for chat and embeddings (or set `RAG_CHAT_API_KEY` / `RAG_EMBEDDING_API_KEY` separately) |
| `RAG_CHAT_MODEL` / `RAG_EMBEDDING_MODEL` | `gemini-3.1-flash-lite` / `gemini-embedding-001` | Models |
| `RAG_EMBEDDING_DIMENSIONS` | `256` | Vector size; the DB column is created with it (a change needs a new database) |
| `RAG_CHAT_PROVIDER`, `RAG_EMBEDDING_PROVIDER` | `openai` | `openai` or `azure` |
| `RAG_CHAT_BASE_URL`, `RAG_EMBEDDING_BASE_URL` | `https://generativelanguage.googleapis.com/v1beta/openai` | Endpoint (for `openai` style include the version prefix, e.g. `https://api.openai.com/v1`) |
| `RAG_DB_URL`, `RAG_DB_USER`, `RAG_DB_PASSWORD` | `jdbc:postgresql://localhost:5433/rag`, `rag`, `rag` | Database (local development defaults) |

## 6. Requirements

**Functional**

1. Answer questions in natural language (English or Russian) using only the handbook; cite the sources.
2. Say clearly when the handbook has no answer; never invent facts.
3. Show retrieved sections with their metadata and search scores; optional filter by category.
4. Optionally show the plain model's answer for comparison.
5. Index the dataset from files, repeatably, without re-embedding unchanged text.
6. Measure retrieval quality on a set of questions with known answers.

**Non-functional:** runs locally with Docker + one command; secrets not in git; failures reported clearly (no stack traces to the client);
transient API errors retried; every behaviour covered by automated tests; settings changeable without code changes.

## 7. Limitations

* **No authentication.** The API and the admin endpoints are for local use; the server binds to loopback. Add security before exposing it.
* **Keyword search is English-only** (`english` text-search configuration). Questions in other languages rely on the embedding model;
  the optional query rewrite translates them to English first, which helps both searches.
* **Keyword score is IDF-weighted term matching, not full BM25** (no term-frequency saturation or length normalisation).
* **The vector size is fixed at database creation.** Changing `RAG_EMBEDDING_DIMENSIONS` or the embedding model family needs a fresh database
  (`docker compose down -v`) or a new migration. Changing only the model name with the same size re-embeds automatically.
* **No conversation memory:** each question is independent. No reranking model, no semantic cache, no per-user token limits.
* **Small data:** the HNSW index and the 20-candidate limit are fine for thousands of chunks; a category filter is applied after the
  nearest-neighbour search, so on very large data sets filtered results may be fewer than requested.
* **Answer quality depends on the chosen LLM.** The evaluation measures retrieval only, not the wording of answers.
* **Fictional data:** the handbook is invented for the exercise.

## 8. How to run

Prerequisites: JDK 17+, Maven 3.6.3+, Docker (Rancher Desktop / Docker Desktop; WSL on Windows), and a Gemini API key
(free tier, created at <https://aistudio.google.com/apikey>). Other providers: see [Using another provider](#using-another-provider).

```powershell
cd module3

# 1. Secrets: copy the template and put your key into .env (git-ignored)
Copy-Item .env.example .env
notepad .env                      # GEMINI_API_KEY=...

# 2. Start the vector database (PostgreSQL + pgvector)
docker compose up -d db

# 3. Run the application (Flyway creates the schema on first start)
mvn spring-boot:run
```

Open <http://127.0.0.1:8080>, press **Re-index dataset** (or call `POST /api/admin/ingest`), and ask a question.
To index automatically at start: `mvn spring-boot:run "-Dspring-boot.run.arguments=--rag.ingestion.on-startup=true"`.

```powershell
# Evaluate retrieval with the real models
curl.exe -X POST "http://127.0.0.1:8080/api/admin/evaluate?k=5"

# Ask from the command line
curl.exe -X POST http://127.0.0.1:8080/api/chat -H "Content-Type: application/json" -d '{\"question\":\"Which days can we deploy to production?\",\"compare\":true}'
```

Stop and clean up: `docker compose down` (add `-v` to delete the stored vectors).

### Using another provider

The defaults use the Gemini API (free, rate-limited tier) through its OpenAI-compatible endpoint. Check the current model names in
your Google AI Studio account: older Gemini models are closed to new users. `gemini-embedding-001` accepts `dimensions=256`, so
the database schema stays unchanged.

Any other OpenAI-compatible provider works the same way: set the provider, endpoint, model names and key in `.env`
(for the Azure OpenAI style use `RAG_*_PROVIDER=azure`; see `.env.example`). If you switch from one embedding model to another on an
existing database, press **Re-index dataset**: vectors of a different model are replaced automatically. A different vector size
needs a new database (`docker compose down -v`, then `docker compose up -d db`).

Good demo questions: _How quickly must a SEV1 page be acknowledged?_ · _What error rate triggers an automatic rollback?_ ·
_I accidentally committed a password to git, what should I do?_ · _Payments are timing out, how do I switch to the backup acquirer?_ ·
_Сколько дней отпуска у сотрудника?_ (Russian question: embeddings + query rewrite) · _What is the capital of France?_ (not in the handbook).

## 9. Tests

```powershell
mvn test
```

87 tests: unit tests (parser, chunker, rank fusion, URL/auth handling, retry/back-off with a mock HTTP server, prompts, RAG pipeline,
idempotent ingestion, evaluator, web layer) and an integration test on a **real PostgreSQL + pgvector** (Testcontainers, needs Docker)
with the real dataset, Flyway schema, HNSW/GIN indexes, hybrid search and the REST API. The integration test replaces the models with
deterministic offline fakes, so it needs no key and checks the plumbing and a regression threshold (hit rate@5 ≥ 0.85), **not** the
semantic quality of the real embedding model: measure that with `POST /api/admin/evaluate`.

### Retrieval quality with the real models

_Run `POST /api/admin/evaluate?k=5` with the real models and write the numbers here:_

| Embedding model | Dimensions | Hit rate@5 | MRR |
|---|---|---|---|
| gemini-embedding-001 | 256 | _fill in_ | _fill in_ |

## 10. Where each task step is in the repository

| # | Task step | Artifact |
|---|---|---|
| 1 | Project description `.md` | this `README.md`, [ADR 0001](docs/adr/0001-pgvector-hybrid-search.md) |
| 2 | Source dataset files | `data/handbook/*.md` (12 annotated documents), `data/eval/questions.json` |
| 3 | Local DB with storage and vector search | `docker-compose.yml`, `src/main/resources/db/migration/V1__create_knowledge_base.sql` |
| 4 | Embeddings client | `embedding/OpenAiCompatibleEmbeddingClient.java` |
| 5 | Fill the DB | `ingestion/` (`IngestionService`, `MarkdownChunker`), `POST /api/admin/ingest` |
| 6 | LLM client (Gemini, any OpenAI-compatible provider) | `llm/OpenAiCompatibleLlmClient.java`, `llm/ModelApiCaller.java` |
| 7 | UI | `src/main/resources/static/index.html` + REST API in `web/` |
| 8 | Join everything (UI → embedding → vector search → LLM) | `rag/RagService.java`, `retrieval/HybridRetriever.java` |
| 9 | Video, link in the `.md` | link at the top of this file |

### Video checklist (1–3 minutes)

1. Show the dataset files and the front matter (step 2) and this README (step 1).
2. `docker compose up -d db`; show the tables in the DB (step 3).
3. Run the app, press **Re-index dataset**, show the chunk count (steps 4–5); mention the embedding client and the LLM client (step 6).
4. Ask a question with **Compare with the plain LLM** on; point to the citation, the sources and the ranks (steps 7–8).
5. Ask a question that is not in the handbook; show the "could not find" answer.
6. Run `POST /api/admin/evaluate` and show hit rate and MRR.
