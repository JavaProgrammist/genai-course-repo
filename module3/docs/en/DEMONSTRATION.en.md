# Demonstration of the system: description for the reviewer

**Language:** English · [Русский](../ru/DEMONSTRATION.ru.md)

The demonstration is recorded **without voice-over**. This text describes the actions performed in it and the expected results.
A shorter version of the same text can be placed in the message that carries the link to the recording.

---

### What the system is

**Nimbus Handbook Assistant** is a RAG (Retrieval-Augmented Generation) system that answers employees' questions about an
engineering handbook (on-call, incidents, deployments, security, runbooks, HR rules). The handbook is a fictional dataset of 12
Markdown documents, split into 69 chunks. The language model answers **only from the retrieved chunks** and cites them as `[1]`, `[2]`.

### How it works (what happens when a question is asked)

1. The question is rewritten into a short English search query by the LLM (optional step).
2. The query is converted to a vector by the embedding model (`gemini-embedding-001`, 256 dimensions).
3. Two searches run in PostgreSQL + pgvector: **vector search** (cosine distance, HNSW index) and **keyword search** (full-text index
   with IDF weights). The results are merged with Reciprocal Rank Fusion; the top 5 chunks are kept.
4. The prompt contains the rules, the 5 numbered chunks and the **original** question. The LLM (`gemini-3.1-flash-lite`)
   writes the answer with citations. If nothing is found, the system replies "I could not find this in the handbook" without calling the LLM.

### Demonstration actions

1. **Environment.** The terminal shows the output of `docker compose ps`: the container `module3-rag-db` (PostgreSQL 17 + pgvector)
   has the status `healthy`. The browser shows the web UI of the running application (`http://127.0.0.1:8080`).
   *Caption: "Local vector DB: PostgreSQL 17 + pgvector in Docker".*

2. **Filling the database.** The **Re-index dataset** button is pressed. The notice below the form reports the result of the indexing
   (12 documents, 69 chunks, how many chunks were embedded and how many were unchanged), and the status line at the top of the page shows
   the indexed counts and the models in use.
   *Caption: "Dataset → chunks → embeddings → vector DB. A repeated run embeds 0 chunks: unchanged ones are skipped".*

3. **A question answered from the handbook.** The question `How quickly must a SEV1 page be acknowledged?` is entered and the **Ask**
   button is pressed. The page shows the answer from the handbook (the acknowledgement time of 5 minutes, with the citation `[1]`),
   the retrieval and generation timings, and the **Sources used** block: the rewritten search query and the retrieved chunks with their
   document, section, and position in the vector search and in the keyword search.
   *Caption: "UI → embeddings → vector + keyword search → LLM with the question and the found documents".*

4. **Comparison with a plain LLM.** The option **Compare with the plain LLM (no handbook)** is enabled and the question
   `How long is the on-call shift?` is submitted. Two answers are shown: the RAG answer (a weekly shift, starting every Tuesday at
   10:00 Asia/Almaty, with the citation `[1]`) and the answer of the same model without documents, which asks to specify the organisation
   because it does not know the fictional handbook.
   *Caption: "The same model without the handbook cannot answer".*

5. **A question in another language.** The question `Сколько дней отпуска у сотрудника?` ("How many vacation days does an employee have?")
   is submitted. The answer is returned in Russian (24 calendar days of paid annual leave, with the citation `[1]`) although the
   documents are in English.
   *Caption: "Russian question, English documents, answer in Russian".*

6. **A question outside the handbook.** The question `What is the capital of France?` is submitted. The system replies
   "I could not find this in the handbook." instead of inventing an answer.
   *Caption: "Out of scope: the system does not guess".*

7. **A metadata filter.** The category `runbook` is selected and the question `How do I switch to the backup acquirer?` is submitted.
   The answer contains the failover command, and all sources belong to one document (`runbook-payment-service`). The category is then set back
   to **All**.
   *Caption: "Search restricted to one category".*

8. **Retrieval evaluation.** The command `curl.exe -X POST "http://127.0.0.1:8080/api/admin/evaluate?k=5"` is executed in the terminal.
   The JSON response shows 18 evaluated questions, `hitRate` = 1.0 and `mrr` ≈ 0.97.
   *Caption: "Retrieval evaluation on 18 questions: hit rate@5 = 1.0, MRR = 0.97".*

### How the task steps are covered

| Task step | Where |
|---|---|
| 1. Project description `.md` | `README.md`, `docs/en/HOW_IT_WORKS.en.md`, `docs/adr/0001-pgvector-hybrid-search.md` |
| 2. Source dataset files | `data/handbook/*.md` (12 documents), `data/eval/questions.json` |
| 3. Local DB with vector search | `docker-compose.yml`, Flyway migration (PostgreSQL + pgvector, HNSW and GIN indexes) |
| 4. Embeddings client | `embedding/OpenAiCompatibleEmbeddingClient` |
| 5. Fill the DB | `ingestion/` (parser, structure-aware chunker, idempotent ingestion) |
| 6. LLM client | `llm/OpenAiCompatibleLlmClient`, `llm/ModelApiCaller` (retries with back-off) |
| 7. UI | `src/main/resources/static/index.html` |
| 8. Join everything | `rag/RagService`, `retrieval/HybridRetriever` |
| 9. Demonstration of operation | the actions described above |

### Results and honest limitations

- Retrieval on the real models: **hit rate@5 = 1.0 and MRR = 0.972** (18 questions; 17 first-place hits, one second-place).
- 90 automated tests (unit tests, mock HTTP server, an integration test with a real pgvector database in Testcontainers).
- The evaluation set is small and written by the author, and the metric is document-level (it does not check the exact paragraph),
  so the numbers show that retrieval works, not that it is perfect on arbitrary questions.
- The keyword search uses the English text configuration; Russian questions work through the embeddings and the query rewrite step.
- There is no authentication: the server listens on `127.0.0.1` only. The data set is fictional.
- The task allowed "DIAL or another LLM provider". The system uses **Google Gemini** (free tier) through its OpenAI-compatible API;
  switching provider is a configuration change (`.env`), not a code change.

### How to run

The system is started from the `module3` directory: the Gemini API key is set as `GEMINI_API_KEY` in `.env`, the database is started with
`docker compose up -d db`, the application with `mvn spring-boot:run`, and the UI is opened at http://127.0.0.1:8080, where the
**Re-index dataset** button fills the database. Details: `docs/en/RUN_GUIDE.en.md`.
