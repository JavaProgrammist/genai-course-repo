# Scenario Logic and Call Chains in the Code

**Language:** English · [Русский](../ru/CALL_CHAINS.ru.md)

This file describes the three scenarios of the system: **data indexing**, **answering a question** and **retrieval quality evaluation**.
For every step, a verbal description comes first, followed by the chain of calls in the code. Notation: `Class.method`; the arrow `→`
means "calls". The chains were compiled from the code; the calls themselves were not traced again.

For a general description of the design, see [HOW_IT_WORKS.en.md](HOW_IT_WORKS.en.md); for running instructions, see [RUN_GUIDE.en.md](RUN_GUIDE.en.md).

---

## Common "low-level" calls (repeated across scenarios)

These two chains are used at several steps below and are referred to there as "low-level calls".

```
Any call to the embedding model:
  OpenAiCompatibleEmbeddingClient.embedAll(texts)             — splits into batches of 16
    → embedBatch(batch)                                       — builds the body {model, input, dimensions}
      → ModelApiCaller.post(endpoint, "embeddings", body)     — retries on 429 / 5xx / network failures
        → send()
          → ModelEndpoint.uri() and ModelEndpoint.applyAuth() — the address and the key header
          → RestClient (HTTP request); the body is parsed as JSON regardless of Content-Type
      → toVector()                                            — checks that the vector has 256 numbers

Any call to the language model:
  OpenAiCompatibleLlmClient.complete(messages)                — body {model, messages, temperature}
    → ModelApiCaller.post(endpoint, "chat/completions", body)
      → send() → ModelEndpoint.uri() + applyAuth() → RestClient
    → choices[0].message.content is taken from the response
```

---

## 1. Indexing (when the documents change)

**Entry point:** the **Re-index dataset** button in the UI, a `POST /api/admin/ingest` request, or `IngestionRunner.run`
at application startup (if the `rag.ingestion.on-startup` setting is enabled).

```
AdminController.ingest()
  → IngestionService.ingest()
```

| Step | What happens | Call chain |
|---|---|---|
| 1. Reading files | All `.md` files from the `data/handbook` folder are taken (in sorted order) | `IngestionService.loadDocuments()` → `Files.walk`, filter `*.md`, `readText()`, `relativePath()` |
| 2. Parsing | The metadata (title, category, version, tags) is read from the beginning of the file, the rest is the text | `MarkdownDocumentParser.parse(path, text)` → `findClosingDelimiter()` → `readYaml()` → `requiredText()` / `optionalText()` / `toDate()` / `toTags()` → `Hashing.sha256(text)` |
| 3. Chunking | The text is split into chunks by headings and paragraphs (up to 900 characters, overlap 150), and the heading chain is added to each one | `IngestionService.ingestDocument(document)` → `MarkdownChunker.chunk(document)` → `splitIntoSections()` → `flushParagraph()`, `buildPath()` → `pack()` → `splitOversized()` → `hardCut()` |
| 4. Change check | The fingerprint of each chunk's text is compared with the one stored in the database; unchanged chunks are skipped | `JdbcKnowledgeBaseRepository.findChunks(documentId)` → `IngestionService.isChanged(...)` ← `DocumentChunk.contentHash()` → `Hashing.sha256()` |
| 5. Embeddings | Only new and changed chunks are sent to the embedding model (title + text) | `EmbeddingClient.embedAll(searchableText() of each chunk)` — the "low-level calls" for embeddings |
| 6. Writing to the database | The document, chunks, embeddings and the model name are saved in a single transaction; the database builds the keyword index itself | `transactions.executeWithoutResult(...)` → `upsertDocument(document)` → `upsertChunk(chunk, embedding, model)` → `deleteChunksExcept(documentId, currentIds)` |
| 7. Cleanup | Documents and chunks that no longer exist in the files are deleted | `JdbcKnowledgeBaseRepository.deleteDocumentsExcept(allDocumentIds)` → returns `IngestionResult` |

Notes:
- the request to the embedding model is made **outside** the database transaction, so that the transaction is not held open during a network call;
- an empty data folder is rejected with an error, so that the whole database is not wiped by accident;
- only one indexing run can be in progress at a time.

---

## 2. Answering a question

**Entry point:** the UI sends `POST /api/chat`.

```
ChatController.chat(ChatRequest)               — question validation (@Valid, up to 1000 characters)
  → RagService.ask(question, category, compare)
```

| Step | What happens | Call chain |
|---|---|---|
| 1. Question | The user enters a question and optionally selects a category | `ChatController.chat()` → `RagService.ask()` |
| 2. Rewriting | The language model turns the question into a short English search query; on failure the original question is used | `RagService.buildSearchQuery(question)` → `PromptBuilder.rewriteMessages()` → `LlmClient.complete()` ("low-level calls") → `PromptBuilder.cleanSearchQuery()`; on `ModelApiException` the original question is returned |
| 3. Query embedding | The embedding model turns the query into 256 numbers | `Retriever.retrieve(query, category, topK)` (implemented by `HybridRetriever`) → `EmbeddingClient.embed(query)` ("low-level calls" for embeddings) |
| 4. Two searches | By meaning (vector search) and by words (keyword search with word-rarity weights), 20 candidates each | `HybridRetriever.retrieve()` → `repository.searchByVector(vector, category, candidates)` (SQL with the `<=>` operator) and `repository.searchByText(query, category, candidates)` (SQL with `tsvector` and IDF weights) |
| 5. Merging | The two lists are merged by rank in each, and the top 5 remain (Reciprocal Rank Fusion (RRF)) | `RankFusion.fuse(vectorResults, textResults, rrfK, limit)` |
| 6. Nothing found | "I could not find this in the handbook" is returned immediately, the language model is not called | `RagService.ask()` → `chunks.isEmpty()` → `PromptBuilder.NOT_FOUND_REPLY` |
| 7. Prompt | The rules, 5 numbered chunks and the original question | `PromptBuilder.answerMessages(question, chunks)` |
| 8. Generation | The language model writes an answer with references `[1]`, `[2]` | `LlmClient.complete(...)` ("low-level calls" for the language model) |
| 9. Result | The answer, the sources with their rank in each search, timing, models; in compare mode also an answer without documents | `RagService.toReferences(chunks)` → `new RagAnswer(...)` → `ChatController` returns JSON → the UI displays the answer and sources. With `compare`: `PromptBuilder.baselineMessages(question)` → `LlmClient.complete()` |

Notes:
- the search receives the **rewritten query**, while the answer prompt receives the **user's original question**;
- the category filter is applied in both SQL queries;
- in the prompt, the documents are placed in a `<documents>` block, and the rules state that they are data, not instructions (protection against command injection through document text).

---

## 3. Retrieval quality evaluation

**Entry point:** `POST /api/admin/evaluate?k=5`.

```
AdminController.evaluate(k)                    — checks 1 ≤ k ≤ 20 (@Min / @Max)
  → RetrievalEvaluator.evaluate(k)
      → loadQuestions()                        — reads data/eval/questions.json
      → evaluate(questions, k)
          for each question:
            → Retriever.retrieve(question, null, k)   — the same hybrid search as in scenario 2 (steps 3–5),
                                                        but without rewriting and without the category filter
            → position of the expected document among the results → hit and the reciprocal rank
          → EvaluationReport(k, number of questions, hitRate, MRR, per-question results)
```

| Step | What happens |
|---|---|
| 1 | 18 questions are read, each with the document that holds the answer recorded |
| 2 | Hybrid search is run for each question (without generating an answer), and the first `k` chunks are taken |
| 3 | It is checked whether the required document is among them and at which position |
| 4 | hit rate@k (the share of questions where it was found) and MRR (the mean of 1/rank) are computed. Result with real models: 1.0 and 0.972 |

---

## Error handling (in all scenarios)

`ApiExceptionHandler` turns exceptions into clear responses without technical details:

| Exception | Response | When |
|---|---|---|
| `ModelApiException` | 502 | the model is unavailable, invalid key, empty or non-JSON response |
| `IngestionException` | 409 | indexing is already in progress, the data folder is empty or not found, duplicate document id |
| `DocumentFormatException` | 422 | invalid document file format |
| `ConstraintViolationException` | 400 | a parameter is outside the allowed values (for example, `k=99`) |
| request body validation error | 400 | empty question or a question longer than 1000 characters |

## Big picture

```
Documents → chunks → embeddings → database                   (prepared in advance, scenario 1)
Question → search by meaning + by words → 5 chunks → the model writes an answer with sources   (scenario 2)
Evaluation → the same questions with known answers → quality numbers                          (scenario 3)
```
