# Run Guide

**Language:** English · [Русский](../ru/RUN_GUIDE.ru.md)

A step-by-step guide to running the project from scratch and what to do if something does not work. All commands are run in PowerShell.
For a description of how everything works, see [HOW_IT_WORKS.en.md](HOW_IT_WORKS.en.md); for the call chains in the code, see [CALL_CHAINS.en.md](CALL_CHAINS.en.md).

## What must be installed (one time)

| What | How to check |
|---|---|
| JDK 17 or newer | `java -version` |
| Maven 3.6.3+ | `mvn -version` |
| Docker (Rancher Desktop with the `dockerd` engine, Docker Desktop, or Docker Engine) | `docker --version` |
| A model key (Gemini or another provider) | see step 2 |

Rancher Desktop (or Docker Desktop) must be **running** before step 3.

---

## Step 1. Go to the module folder

All commands are run from the `module3` folder (from the repository root): the data paths and the `.env` file are resolved relative to the current folder.

```powershell
cd module3
```

## Step 2. Configure the key and models (one time)

1. Create a local `.env` file from the template (the file is excluded from git, so secrets will not end up in the repository):

```powershell
Copy-Item .env.example .env
```

2. Open `.env` and enter your Google Gemini key (created at https://aistudio.google.com/apikey):

```
GEMINI_API_KEY=<key>
```

The default address and models already point to Gemini (`gemini-3.1-flash-lite` for chat and `gemini-embedding-001` with 256 dimensions
for embeddings), so the remaining lines are only needed for a different provider. If the chat and embedding keys must be
different, set `RAG_CHAT_API_KEY` and `RAG_EMBEDDING_API_KEY` instead of `GEMINI_API_KEY`.

Rules for `.env`: no spaces around `=`, no quotes, and never copy the key anywhere else (not into chat, not into the README, not into `.env.example`).

## Step 3. Start the database

```powershell
docker compose up -d db
```

Check that it is ready (the Status column should show `healthy`):

```powershell
docker compose ps
```

The first start downloads the `pgvector/pgvector:pg17` image and takes a minute or two. The database is reachable only from the local machine, on port **5433**.

## Step 4. Start the application

```powershell
mvn spring-boot:run
```

A successful start is indicated by `Started Module3Application` in the console and no errors. On the first start, Flyway creates the tables by itself.
The console is occupied by the application, so run the remaining commands in another PowerShell window.

Settings from `.env` are read **only at startup**: after any change to `.env`, the application must be stopped (`Ctrl+C`) and started again.

## Step 5. Index the data

Open http://127.0.0.1:8080 and click **Re-index dataset**. Or from the console:

```powershell
curl.exe -X POST http://127.0.0.1:8080/api/admin/ingest
```

Expected result: 12 documents, 69 chunks, and the same number received embeddings. Running it again is safe: unchanged chunks
are skipped.

## Step 6. Ask a question

In the UI at http://127.0.0.1:8080 or from the console (the body goes through a file, to avoid struggling with quotes):

```powershell
'{"question":"How quickly must a SEV1 page be acknowledged?","compare":true}' | Set-Content -Encoding utf8 -NoNewline "$env:TEMP\q.json"
```

```powershell
curl.exe -X POST http://127.0.0.1:8080/api/chat -H "Content-Type: application/json" -d "@$env:TEMP\q.json"
```

Good questions for a demo:
- _How quickly must a SEV1 page be acknowledged?_
- _What error rate triggers an automatic rollback?_
- _I accidentally committed a password to git, what should I do?_
- _Сколько дней отпуска у сотрудника?_ (How many vacation days does an employee have?) (a question in Russian)
- _What is the capital of France?_ (the handbook has no answer, and the system should honestly say so)

The `compare` flag adds the model's answer without the retrieved documents, so the difference from RAG is visible.

## Step 7. Evaluate retrieval quality (for the README and the video)

```powershell
curl.exe -X POST "http://127.0.0.1:8080/api/admin/evaluate?k=5"
```

The response contains `hitRate` (the share of questions for which the required document is found in the top 5) and `mrr`. These numbers must be entered into the table
in the README (the section on evaluation).

## Step 8. Stop

1. The application: `Ctrl+C` in its window.
2. The database (the data is preserved):

```powershell
docker compose down
```

3. A full cleanup together with the data (a new indexing run will be required):

```powershell
docker compose down -v
```

---

## Tests (no keys and no internet)

```powershell
mvn test
```

90 tests are expected to pass without errors. The integration test with a real database uses Docker; if Docker is not running, it is skipped.

## Quick troubleshooting

| Symptom | Cause | What to do |
|---|---|---|
| `Connection to localhost:5433 refused` | the database is not running (the container stopped, Rancher Desktop was restarted) | `docker compose up -d db`, then `docker compose ps` |
| The container exits immediately (`Exited`) | the port is taken, no disk space, Docker is not ready | `docker compose logs --tail 30 db` |
| `Dataset folder not found: …\data\handbook` | the application was not started from `module3` | `cd` into `module3` and start again |
| `API key … is not configured` | `.env` is not found or the keys are empty | check that `.env` is in `module3`, and restart |
| `Model API is unreachable …` (with a cause in parentheses) | no network access to the provider, a proxy, a wrong address in `.env` | check `RAG_*_BASE_URL` and test the address with `curl.exe -v` |
| `Model API returned a response that is not JSON … : OK` | the provider returned something other than a model response (for example, a gateway or filter returned an `OK` stub) | check the address with a `curl.exe -i` request; switch providers if necessary |
| `404 … model … no longer available` | an outdated model name | take the current name from the provider's model list |
| `429` | the free-tier limit has been exceeded | wait; the application retries the request 4 times on its own |
| An error about the vector size | the embedding model was changed to one with a different dimension | `RAG_EMBEDDING_DIMENSIONS` and `docker compose down -v` + `up -d db` |
| `docker` not found or the daemon does not respond | Rancher Desktop is not running | start Rancher Desktop and try again |

If the error is not in the table: the last lines of the application console (the `Caused by:` block) and `docker compose logs --tail 30 db` usually
show the cause. Keys are not printed in these logs.

## Quick cheat sheet

```powershell
cd module3
docker compose up -d db
mvn spring-boot:run
# in another window: open http://127.0.0.1:8080 → Re-index dataset → ask a question
```
