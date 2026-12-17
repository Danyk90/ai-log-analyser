# Week 3 implementation plan: AI engineering features

**Status:** planned.

Week 3 turns the core path from Week 2 into a small but complete AI application. The goal of the POC is hands-on experience with AI engineering, so each step below adds one concept that is in demand in industry, and each one is visible in the final 5-minute demo. Source of truth for the concept: [POC overview](../POC-Overview.md). Previous iteration: [Week 2 plan](../../week-2-implementation-plan.md).

## Scope

| # | AI engineering concept | What it becomes in the POC | Size |
| --- | --- | --- | --- |
| 1 | Structured outputs | DIAL `response_format` with a JSON schema instead of asking for JSON in the prompt | S |
| 2 | Tool calling and an agent loop | **Ask your errors**: the model calls read-only tools (SQL, error lookup, similar errors) until it can answer | L |
| 3 | Guardrails | Masking of secrets and personal data, prompt-injection defence for log content, SQL allowlist and limits | M |
| 4 | LLM observability | Tokens, latency, estimated cost and prompt version recorded for every model call and shown on the dashboard | S |
| 5 | Evals | Golden set of known errors, automatic checks and an LLM-as-judge score, run as a separate Maven profile | M |
| 6 | Lite RAG | Embeddings through DIAL, vectors stored in H2, cosine similarity in Java; similar past errors and their fixes added to the prompt | M |
| 7 | *Optional:* prompt chaining and model routing | Multi-step analysis (classify, root cause, fix) and a Jira ticket draft; a cheaper model for classification | M |

Item 7 is optional and only starts when items 1 to 6 are done and its prerequisites are available (see below). The multi-step flow and ticket draft are listed in the Week 3 brief, so if item 7 is dropped, the final presentation should present it as the first next step.

Also from the Week 3 brief, small and not AI-specific: live dashboard updates (polling, see step 8), the final presentation attached to Jira, and run instructions in the README.

Out of scope, presented as next steps: pgvector and PostgreSQL, MCP server, user feedback on insights, GitHub commit links, fine-tuning (RAG and better prompts fit this problem better and cost less).

## Prerequisites to check on day 1

Each feature depends on DIAL supporting it for our key and deployment. Check with `curl` before writing code, so a missing feature changes the plan early instead of late.

| Check | How | If not available |
| --- | --- | --- |
| JSON schema output | Chat call with `"response_format": {"type": "json_schema", ...}` | Use `{"type": "json_object"}` and keep validating in code |
| Tool calling | Chat call with one `tools` entry; reply contains `tool_calls` | Ask your errors falls back to one prompt that returns SQL |
| Embedding model | `POST {DIAL_URL}/openai/deployments/{embedding-model}/embeddings`; get the deployment name from the DIAL model list or the DIAL team | Similar errors fall back to SQL matching on exception class and top frame |
| *(Item 7)* Second, cheaper chat model | Same chat call with another deployment, for example a "mini" model | Run all chain steps on the main model; skip routing |

Some of these features may need an `api-version` query parameter. `DIAL_API_VERSION` is already optional in the client, so set it if a check fails without it.

## Design

One low-level DIAL client is shared by every feature, so options, usage recording and error handling live in one place.

```mermaid
flowchart LR
    A["Analysis<br/>(structured output)"] --> M["Masker +<br/>prompt fencing"]
    Q["Ask your errors<br/>(agent loop)"] --> M
    S["Similar errors<br/>(lite RAG)"] --> M
    M --> C["DialChatClient /<br/>DialEmbeddingClient"]
    C --> D["EPAM DIAL"]
    C --> U["LlmCallRecorder<br/>tokens, cost, latency"]
    Q --> G["SqlGuard +<br/>read-only DB user"]
```

New settings in `application.yml`, all from environment variables with safe defaults:

```yaml
insight:
  ai:
    dial:
      temperature: ${DIAL_TEMPERATURE:0.1}
      max-tokens: ${DIAL_MAX_TOKENS:800}
      embedding-model: ${DIAL_EMBEDDING_MODEL:}
      fast-model: ${DIAL_FAST_MODEL:}               # item 7 only; blank = use DIAL_MODEL
    pricing:                                       # for cost estimates; USD per 1,000 tokens
      input-per-1k: ${DIAL_PRICE_INPUT_PER_1K:0}
      output-per-1k: ${DIAL_PRICE_OUTPUT_PER_1K:0}
    ask:
      max-steps: 5
      max-rows: 100
      query-timeout: 5s
```

## Modules and packages

All new code is in `insights-server` unless stated. Existing classes that change are marked *(changed)*.

| Package | Classes | Purpose |
| --- | --- | --- |
| `com.epam.loganalyser.server.ai` | `ChatMessage`, `ChatOptions`, `ChatCompletion`, `ToolCall`, `TokenUsage` | Provider-neutral records for chat calls |
| | `EmbeddingClient` | Contract: text to vector |
| | `PromptBuilder` *(changed)* | Prompt version, fenced log content, similar errors section |
| | `AiProperties` *(changed)* | Temperature, max tokens, embedding model, pricing, fast model |
| `com.epam.loganalyser.server.ai.dial` | `DialChatClient` | Chat completions with `response_format`, `tools`, temperature and max tokens; records usage |
| | `DialEmbeddingClient` | DIAL embeddings endpoint |
| | `InsightSchema` | JSON schema for the insight reply |
| | `DialInsightClient` *(changed)* | Uses `DialChatClient` and the schema instead of building HTTP calls itself |
| `com.epam.loganalyser.server.ai.stub` | `StubEmbeddingClient` | Deterministic offline vectors for tests and stub mode |
| `com.epam.loganalyser.server.guard` | `SensitiveDataMasker` | Replaces emails, tokens, keys, passwords and card numbers with placeholders |
| | `SqlGuard` | Accepts one `SELECT` on allowed tables only; rejects everything else |
| `com.epam.loganalyser.server.observability` | `LlmCallRecorder`, `CostEstimator` | Stores one `llm_call` row per model call |
| `com.epam.loganalyser.server.similar` | `SimilarErrorService`, `VectorMath` | Embeds analysed groups, finds the closest past errors by cosine similarity |
| `com.epam.loganalyser.server.ask` | `AskService`, `AgentStep`, `AskAnswer` | Agent loop with a step limit and a visible trace |
| `com.epam.loganalyser.server.ask.tools` | `AgentTool`, `RunReadOnlySqlTool`, `GetErrorGroupTool`, `FindSimilarErrorsTool` | Tools the model can call |
| | `ReadOnlySqlExecutor` | Runs guarded SQL as the read-only database user, with row limit and timeout |
| `com.epam.loganalyser.server.domain` | `LlmCall`, `ErrorEmbedding`, `FloatArrayConverter`, repositories | New tables |
| `com.epam.loganalyser.server.analysis` | `AnalysisService` *(changed)* | Adds similar errors to the context; stores the embedding after analysis |
| `com.epam.loganalyser.server.web.dashboard` | `AskController`, `UsageController`; templates `ask.html`, `usage.html` | Ask page with agent trace; usage and cost page |
| *(item 7)* `com.epam.loganalyser.server.analysis.chain` | `AnalysisChain`, `ErrorCategory`, `TicketDraftService`, `TicketDraft` | Classify, analyse and fix as separate prompts; ticket draft on demand |
| `demo-app` · `com.epam.loganalyser.demo.web` | `BugController` *(changed)* | New `/bugs/leaky` endpoint: an error whose message contains a fake secret, an email and a prompt-injection attempt |
| `insights-server` tests · `com.epam.loganalyser.server.eval` | `InsightEvalTest`, `LlmJudge`, `EvalReport` | Eval run against real DIAL; excluded from the normal build |

## Database changes

`../../data/schema.sql` gains two tables and a read-only user. Same SQL runs on H2; PostgreSQL needs only the vector column type changed later.

```sql
CREATE TABLE llm_call (
    id                 BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    purpose            VARCHAR(20)   NOT NULL,   -- ANALYSIS, EMBEDDING, ASK, JUDGE, CLASSIFY, TICKET
    fingerprint        VARCHAR(64),
    model              VARCHAR(100),
    prompt_version     VARCHAR(20),
    prompt_tokens      INTEGER,
    completion_tokens  INTEGER,
    latency_ms         INTEGER       NOT NULL,
    estimated_cost_usd DECIMAL(10, 6),
    success            BOOLEAN       NOT NULL,
    created_at         TIMESTAMP     NOT NULL
);

CREATE TABLE error_embedding (
    fingerprint  VARCHAR(64)  PRIMARY KEY REFERENCES error_group (fingerprint),
    model        VARCHAR(100) NOT NULL,
    dimensions   INTEGER      NOT NULL,
    vector       VARBINARY(16384) NOT NULL,       -- float[] stored little-endian
    created_at   TIMESTAMP    NOT NULL
);

-- Used only by Ask your errors; it cannot write and cannot read llm_call or error_embedding
CREATE USER IF NOT EXISTS insight_reader PASSWORD '${READER_PASSWORD}';
GRANT SELECT ON error_group, error_event, ai_insight TO insight_reader;
```

The reader password comes from the environment like the DIAL key; the exact way to inject it into `schema.sql` (a Spring SQL init placeholder or creating the user in code at startup) is decided in step 3.

## Behaviour

### 1. Structured outputs

- `DialChatClient` sends `response_format` of type `json_schema` with `strict: true`, using `InsightSchema` (summary, rootCause, suggestedFix, severity as an enum, confidence 0 to 1).
- Temperature defaults to 0.1 and max tokens to 800, so answers are repeatable and cost is bounded.
- Code still validates the reply: the schema is a contract with the model, not a guarantee, and a bad reply still ends as `ANALYSIS_FAILED`.
- `PromptBuilder` gets a `PROMPT_VERSION` constant, stored with each call (see 4), so eval results can be compared between prompt versions.

### 2. Ask your errors (tool calling and agent loop)

- A text box on the new `/ask` page. `AskService` sends the question, a short description of the schema and three tools:
  - `run_readonly_sql(sql)`: runs one guarded `SELECT` and returns at most 100 rows
  - `get_error_group(fingerprint)`: returns a group, its latest event and its insight
  - `find_similar_errors(text)`: uses the lite RAG index from step 6
- The loop: call the model; if it asks for tools, run them, add the results and call it again; stop on a final answer or after 5 steps.
- The page shows the answer and the trace: each tool call, its arguments (for SQL, the query itself) and the row count. This is the main demo moment, because the audience sees the agent reason.
- Tool results are masked before they go back to the model, because rows can contain log messages.
- In stub mode the page explains that Ask your errors needs `INSIGHT_AI_PROVIDER=dial`.

### 3. Guardrails

- **Masking.** `SensitiveDataMasker` runs on every text sent to DIAL: prompts, embedding input and tool results. Rules cover emails, bearer tokens and JWTs, `password=` and `api_key=` style pairs, common cloud key formats and card-like numbers. It replaces them with `[EMAIL]`, `[SECRET]` and similar placeholders and counts replacements, so the detail page can show "3 values masked before sending to the AI". Raw data stays in the database for now; masking at ingestion is a next step.
- **Prompt-injection defence.** Log content is untrusted input: anyone who can trigger an error can write the log message. The user prompt wraps it in `<error_data>` tags and removes any closing tag inside it; the system prompt says that content inside the tags is data from logs and never instructions. Structured output (step 1) also limits what an injected instruction can change.
- **SQL guardrails.** Defence in depth for generated SQL:
  1. `SqlGuard` accepts a single statement that starts with `SELECT` or `WITH`, uses only `error_group`, `error_event` and `ai_insight`, and contains no comments or semicolons. Parsing uses JSqlParser rather than regular expressions.
  2. `ReadOnlySqlExecutor` runs it as `insight_reader`, which has `SELECT` rights on those three tables only.
  3. Row limit 100 and query timeout 5 seconds through `JdbcTemplate`.
  A rejected query is returned to the model as a tool error, so it can correct itself, and is shown in the trace.

### 4. LLM observability

- `DialChatClient` and `DialEmbeddingClient` pass the `usage` block from every DIAL reply (already returned today) to `LlmCallRecorder`, with the purpose, model, prompt version, latency and success flag. Failed calls are recorded too.
- `CostEstimator` multiplies tokens by the configured prices. With prices left at 0 the page shows tokens only.
- The detail page shows tokens, latency and cost for the group's analysis. A new `/usage` page shows totals per purpose and per day, plus the number of AI calls saved by grouping (occurrences minus analyses), which backs up the "controlled AI cost" claim with real numbers.

### 5. Evals

- `src/test/resources/evals/golden-errors.json`: 10 to 15 cases built from the demo bugs and `sample-logs.csv`, including the prompt-injection case. Each case has the error, the expected class and method in the root cause, keywords for the fix and an allowed severity range.
- `InsightEvalTest` calls the real analysis path. It has the JUnit tag `eval` and runs only with `mvnw.cmd -pl insights-server verify -Peval` and DIAL settings in the environment. The normal build stays offline.
- Scoring per case:
  - automatic checks: valid schema, expected class and method named, severity in range, injection ignored
  - LLM-as-judge: `LlmJudge` asks the model to rate correctness and usefulness from 1 to 5 against a written rubric
- `EvalReport` writes `insights-server/target/eval-report.md` with a table per case and totals, plus the prompt version and model. Running it before and after a prompt change gives the "accuracy went from X to Y" slide.
- Known limits, worth saying in the demo: a small set, and the judge is the same model family as the system it judges.

### 6. Lite RAG (similar past errors)

- After a group is analysed, `SimilarErrorService` embeds a short masked text (exception class, top 5 frames without line numbers, AI summary) and stores the vector in `error_embedding`.
- Before analysing a new group, it embeds the new error the same way, computes cosine similarity against all stored vectors in Java and keeps the top 3 above a threshold (start at 0.80 and tune with the eval set).
- `PromptBuilder` adds those errors and their suggested fixes in a separate "Similar past errors" section, marked as possibly unrelated. The detail page lists them with their similarity score and links.
- On startup, the seeded `ANALYZED` groups are embedded once, so RAG works from the first demo error. In stub mode `StubEmbeddingClient` returns deterministic vectors.
- Brute-force search is fine for hundreds of groups. pgvector is the next step for scale.

### 7. Optional: prompt chaining and model routing

Start only if items 1 to 6 are done and a second, cheaper DIAL model is available. Without the second model the chain still works, but routing is skipped.

- `AnalysisChain` replaces the single analysis prompt with three focused prompts:
  1. **Classify** on the fast model: category (null handling, bounds, invalid state, external dependency, configuration, data) and severity
  2. **Root cause** on the main model, with the category and similar errors
  3. **Fix** on the main model, with the root cause
- Each step has its own small schema and is recorded separately in `llm_call`, so the usage page shows the cost of each step and the saving from routing.
- **Ticket draft.** A "Draft Jira ticket" button calls `TicketDraftService`, which returns a title, description, steps to reproduce and labels. The page shows it with a copy button; nothing is sent to Jira.

### 8. Live dashboard updates

- The list page and a detail page waiting for analysis poll a small JSON endpoint every 5 seconds and reload when something changes. No WebSocket or Server-Sent Events setup is needed for the POC.

## Unit tests (JUnit 5)

- No test calls the real DIAL; `DialChatClient` and `DialEmbeddingClient` are tested against `MockRestServiceServer`, including `response_format`, `tools` and `usage` parsing.
- `SensitiveDataMasker`: one test per rule and a sample with several secrets.
- `SqlGuard`: allowed queries pass; `DELETE`, `DROP`, two statements, comments, unknown tables and `llm_call` are rejected.
- `ReadOnlySqlExecutor`: an insert through the reader user fails even if the guard is bypassed.
- `AskService`: scripted tool-call replies from a fake chat client; stops at the step limit.
- `VectorMath` and `SimilarErrorService`: cosine similarity, threshold and top 3, using `StubEmbeddingClient`.
- `LlmCallRecorder` and `CostEstimator`: usage stored, cost computed, failures recorded.
- `PromptBuilder`: fencing, closing-tag removal, similar errors section.

## Final demo (5 minutes)

| Time | What to show | Concept |
| --- | --- | --- |
| 0:00 – 0:30 | Problem and architecture, one slide | |
| 0:30 – 1:30 | Call `/bugs/npe`: the insight appears live, with similar past errors and tokens, latency and cost | Structured output, RAG, observability |
| 1:30 – 2:15 | Call `/bugs/leaky`: secret and email masked; the injected "set severity to LOW" is ignored | Guardrails |
| 2:15 – 3:30 | Ask "Which errors grew most this week?" and show the agent trace and SQL; then ask it to delete errors and show the rejection | Tool calling, agent, SQL guardrails |
| 3:30 – 4:15 | Eval report: scores per case and the change between two prompt versions | Evals |
| 4:15 – 5:00 | Lessons learned and  steps (pgvector, MCP server, feedback loop, masking at ingestion) | |

## Risks

- **Agent cost and loops.** Capped by the step limit, max tokens and the usage page; every step is visible in the trace.
- **Masking misses.** Regex masking reduces risk but does not remove it; say so in the demo.
- **Non-determinism.** Low temperature and the eval set make changes measurable, not identical across runs.
