# Week 3 implementation plan: AI engineering features

**Status:** in progress. Iteration 1 (items 1, 3 and 4) is done; items 2, 5, 6 and 8 are next.

Week 3 turns the core path from Week 2 into a small but complete AI application. The goal of the POC is hands-on experience with AI engineering, so each step below adds one concept that is in demand in industry, and each one is visible in the final 5-minute demo. Source of truth for the concept: [POC overview](../POC-Overview.md). Previous iteration: [Week 2 plan](week-2-implementation-plan.md).

## Progress

| # | Item | Status | Notes |
| --- | --- | --- | --- |
| 1 | Structured outputs | Done | Strict `json_schema` by default; `DIAL_RESPONSE_FORMAT` falls back to `json_object` or `none` without a code change |
| 2 | Ask your errors | Not started | Its SQL guardrails are built and tested already (item 3) |
| 3 | Guardrails | Done | Masking, prompt fencing, SQL guard, read-only reader user and executor; `/bugs/leaky` in demo-app |
| 4 | LLM observability | Done | `llm_call` table, cost estimate, detail page usage, `/usage` page |
| 5 | Evals | Not started | |
| 6 | Lite RAG | Not started | |
| 7 | *Optional:* chaining and routing | Not started | |
| 8 | Live dashboard updates | Not started | |

Still open from day 1: the DIAL prerequisite checks below have not been run against our key yet. Run the JSON schema check first; if it fails, set `DIAL_RESPONSE_FORMAT=json_object`.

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
| JSON schema output | Chat call with `"response_format": {"type": "json_schema", ...}` | Set `DIAL_RESPONSE_FORMAT=json_object` (or `none`); the reply is validated in code either way |
| Tool calling | Chat call with one `tools` entry; reply contains `tool_calls` | Ask your errors falls back to one prompt that returns SQL |
| Embedding model | `POST {DIAL_URL}/openai/deployments/{embedding-model}/embeddings`; get the deployment name from the DIAL model list or the DIAL team | Similar errors fall back to SQL matching on exception class and top frame |
| *(Item 7)* Second, cheaper chat model | Same chat call with another deployment, for example a "mini" model | Run all chain steps on the main model; skip routing |

Some of these features may need an `api-version` query parameter. `DIAL_API_VERSION` is already optional in the client, so set it if a check fails without it.

## Design

One low-level DIAL client is shared by every feature, so options, usage recording and error handling live in one place.

```mermaid
flowchart LR
    A["Analysis<br/>(structured output,<br/>prompt fencing)"] --> C
    Q["Ask your errors<br/>(agent loop)"] --> C
    S["Similar errors<br/>(lite RAG)"] --> C
    C["ChatClient: DialChatClient /<br/>DialEmbeddingClient<br/>masks every message"] --> D["EPAM DIAL"]
    C --> U["LlmCallRecorder<br/>tokens, cost, latency"]
    Q --> G["SqlGuard +<br/>ReadOnlySqlExecutor<br/>(reader DB user)"]
```

Masking sits inside `DialChatClient`, not in each feature: it is the one place where chat requests leave the application, so a new feature cannot forget it. Prompt fencing stays in `PromptBuilder`, because only the prompt knows which parts came from logs.

Settings in `application.yml`, all from environment variables with safe defaults. Items 1, 3 and 4 added the ones without a comment; the rest come with their items:

```yaml
insight:
  ai:
    dial:
      temperature: ${DIAL_TEMPERATURE:0.1}         # blank = leave to the model (some models reject it)
      max-tokens: ${DIAL_MAX_TOKENS:800}
      response-format: ${DIAL_RESPONSE_FORMAT:json_schema}   # json_schema | json_object | none
      embedding-model: ${DIAL_EMBEDDING_MODEL:}    # item 6
      fast-model: ${DIAL_FAST_MODEL:}              # item 7 only; blank = use DIAL_MODEL
    pricing:                                       # for cost estimates; USD per 1,000 tokens
      input-per-1k: ${DIAL_PRICE_INPUT_PER_1K:0}
      output-per-1k: ${DIAL_PRICE_OUTPUT_PER_1K:0}
    ask:                                           # item 2
      max-steps: 5
  guard:
    sql:
      allowed-tables: error_group, error_event, ai_insight
      max-rows: 100
      query-timeout: 5s
      max-length: 4000
      reader-username: insight_reader
      reader-password: ${INSIGHT_READER_PASSWORD:} # blank = random per startup, enough for in-memory H2
      provision-reader: true                       # create the user at startup (H2 syntax)
```

The row limit and timeout moved from `ask` to `guard.sql`: they belong to the guardrail, not to the agent.

## Modules and packages

All new code is in `insights-server` unless stated. Existing classes that change are marked *(changed)*; classes already built are marked ✅.

| Package | Classes | Purpose |
| --- | --- | --- |
| `com.epam.loganalyser.server.ai` | ✅ `ChatClient` | Contract for one chat call; implementations mask messages and record usage |
| | ✅ `ChatMessage`, `ChatOptions`, `ChatCompletion`, `TokenUsage`, `ResponseSchema` | Provider-neutral records for chat calls; `ChatOptions` carries purpose, fingerprint and prompt version for observability |
| | `ToolCall` *(item 2)* | Tool call requested by the model |
| | `EmbeddingClient` *(item 6)* | Contract: text to vector |
| | ✅ `PromptBuilder` *(changed)* | `PROMPT_VERSION`, fenced log content; similar errors section comes with item 6 |
| | ✅ `ErrorContext`, `InsightResult` *(changed)* | Fingerprint of the group being analysed; number of masked values |
| | ✅ `AiProperties` *(changed)* | Temperature, max tokens, response format, pricing; embedding and fast model come later |
| `com.epam.loganalyser.server.ai.dial` | ✅ `DialChatClient` | Chat completions with `response_format`, temperature and max tokens; masks, records usage; `tools` come with item 2 |
| | `DialEmbeddingClient` *(item 6)* | DIAL embeddings endpoint |
| | ✅ `InsightSchema` | JSON schema for the insight reply, built from the `Severity` enum |
| | ✅ `DialInsightClient` *(changed)* | Uses `ChatClient` and the schema instead of building HTTP calls itself |
| `com.epam.loganalyser.server.ai.stub` | ✅ `StubInsightClient` *(changed)* | Also reports how many values would be masked, so guardrails show offline |
| | `StubEmbeddingClient` *(item 6)* | Deterministic offline vectors for tests and stub mode |
| `com.epam.loganalyser.server.guard.masking` | ✅ `SensitiveDataMasker`, `MaskingRule`, `MaskedText` | Replaces emails, tokens, keys, passwords and card numbers with placeholders and counts them |
| `com.epam.loganalyser.server.guard.sql` | ✅ `SqlGuard`, `ValidatedQuery`, `SqlRejectedException` | Accepts one `SELECT` on allowed tables and functions only; rejects everything else |
| | ✅ `ReadOnlySqlExecutor`, `QueryResult`, `SqlExecutionException` | Runs guarded SQL as the reader user, with row limit and timeout |
| | ✅ `ReaderAccount`, `ReaderAccountProvisioner`, `SqlGuardProperties` | Creates the reader user and its grants; settings |
| `com.epam.loganalyser.server.config` | ✅ `SqlGuardConfig` | Guard, reader account and a separate reader connection pool |
| `com.epam.loganalyser.server.observability` | ✅ `LlmCallRecorder`, `LlmCallMetrics`, `CostEstimator` | Stores one `llm_call` row per model call |
| | ✅ `UsageReportService`, `UsageReport` | Totals for the usage page |
| `com.epam.loganalyser.server.similar` | `SimilarErrorService`, `VectorMath` *(item 6)* | Embeds analysed groups, finds the closest past errors by cosine similarity |
| `com.epam.loganalyser.server.ask` | `AskService`, `AgentStep`, `AskAnswer` *(item 2)* | Agent loop with a step limit and a visible trace |
| `com.epam.loganalyser.server.ask.tools` | `AgentTool`, `RunReadOnlySqlTool`, `GetErrorGroupTool`, `FindSimilarErrorsTool` *(item 2)* | Tools the model can call; `RunReadOnlySqlTool` delegates to `ReadOnlySqlExecutor` |
| `com.epam.loganalyser.server.domain` | ✅ `LlmCall`, `LlmPurpose`, `LlmCallRepository`, `LlmUsageByPurpose`, `LlmUsageByDay` | New table and its aggregate queries |
| | ✅ `AiInsight` *(changed)*, `ErrorGroupRepository` *(changed)* | `maskedValues`; total occurrences |
| | `ErrorEmbedding`, `FloatArrayConverter` *(item 6)* | Vector table |
| `com.epam.loganalyser.server.analysis` | ✅ `AnalysisService` *(changed)* | Passes the fingerprint, stores masked values; similar errors and embedding come with item 6 |
| `com.epam.loganalyser.server.web.dashboard` | ✅ `UsageController`, `DashboardController` *(changed)*; templates `usage.html`, `error-detail.html` | Usage and cost page; tokens, latency, cost and masked values on the detail page |
| | `AskController`, `ask.html` *(item 2)* | Ask page with agent trace |
| *(item 7)* `com.epam.loganalyser.server.analysis.chain` | `AnalysisChain`, `ErrorCategory`, `TicketDraftService`, `TicketDraft` | Classify, analyse and fix as separate prompts; ticket draft on demand |
| `demo-app` · `com.epam.loganalyser.demo` | ✅ `web.BugController` *(changed)*, `shop.AccountService` | `/bugs/leaky`: an error whose message contains a fake password, API key, email and a prompt-injection attempt |
| `insights-server` tests · `com.epam.loganalyser.server.eval` | `InsightEvalTest`, `LlmJudge`, `EvalReport` *(item 5)* | Eval run against real DIAL; excluded from the normal build |

## Database changes

[`data/schema.sql`](../../data/schema.sql) gains two tables and one column; the read-only user is created in code. Same SQL runs on H2; PostgreSQL needs only the vector column type changed later.

Done in iteration 1: `llm_call` (with a `CHECK` on `purpose` and indexes on `fingerprint` and `created_at`) and `ai_insight.masked_values INTEGER NOT NULL DEFAULT 0`. `error_embedding` comes with item 6.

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

**Decided in step 3:** the user is created in code at startup, not in `schema.sql`. `ReaderAccountProvisioner` runs after the schema and seed scripts and issues `CREATE USER IF NOT EXISTS`, `ALTER USER ... SET PASSWORD` and the `GRANT`, so it is idempotent. The password comes from `INSIGHT_READER_PASSWORD`; if that is blank, a random one is generated at each startup. That is enough for in-memory H2, because the password never has to leave the process. On PostgreSQL a DBA would create the user, and `provision-reader: false` turns this off.

H2 lets only admins pass settings such as `DB_CLOSE_DELAY` in the JDBC URL, so the reader pool connects with the URL minus its `;` settings. The application's own pool keeps the in-memory database open.

## Behaviour

### 1. Structured outputs ✅

- `DialChatClient` sends `response_format` of type `json_schema` with `strict: true`, using `InsightSchema` (summary, rootCause, suggestedFix, severity as an enum, confidence 0 to 1).
- Temperature defaults to 0.1 and max tokens to 800, so answers are repeatable and cost is bounded.
- Code still validates the reply: the schema is a contract with the model, not a guarantee, and a bad reply still ends as `ANALYSIS_FAILED`.
- `PromptBuilder` gets a `PROMPT_VERSION` constant (`insight-v2`), stored with each call (see 4), so eval results can be compared between prompt versions.

As built:

- `DIAL_RESPONSE_FORMAT` picks `json_schema` (default), `json_object` or `none`, so a deployment without schema support needs an env var, not a code change. The code-fence fallback in `DialInsightClient` stays for `none`.
- Strict mode cannot express "0 to 1", so the schema only says `number`; the code clamps confidence and rounds it to 2 decimals.
- `DialChatClient` also fails cleanly when the reply is unusable: no choices, a `refusal`, `finish_reason: length` (cut off at max tokens) or `content_filter`. These calls are recorded with `success = false`.
- A blank `DIAL_TEMPERATURE` leaves the field out of the request, for models that reject it.

### 2. Ask your errors (tool calling and agent loop)

- A text box on the new `/ask` page. `AskService` sends the question, a short description of the schema and three tools:
  - `run_readonly_sql(sql)`: runs one guarded `SELECT` and returns at most 100 rows
  - `get_error_group(fingerprint)`: returns a group, its latest event and its insight
  - `find_similar_errors(text)`: uses the lite RAG index from step 6
- The loop: call the model; if it asks for tools, run them, add the results and call it again; stop on a final answer or after 5 steps.
- The page shows the answer and the trace: each tool call, its arguments (for SQL, the query itself) and the row count. This is the main demo moment, because the audience sees the agent reason.
- Tool results are masked before they go back to the model, because rows can contain log messages.
- In stub mode the page explains that Ask your errors needs `INSIGHT_AI_PROVIDER=dial`.

### 3. Guardrails ✅

- **Masking.** `SensitiveDataMasker` runs on every text sent to DIAL: prompts, embedding input and tool results. Rules cover emails, bearer tokens and JWTs, `password=` and `api_key=` style pairs, common cloud key formats and card-like numbers. It replaces them with `[EMAIL]`, `[SECRET]` and similar placeholders and counts replacements, so the detail page can show "3 values masked before sending to the AI". Raw data stays in the database for now; masking at ingestion is a next step.
- **Prompt-injection defence.** Log content is untrusted input: anyone who can trigger an error can write the log message. The user prompt wraps it in `<error_data>` tags and removes any closing tag inside it; the system prompt says that content inside the tags is data from logs and never instructions. Structured output (step 1) also limits what an injected instruction can change.
- **SQL guardrails.** Defence in depth for generated SQL:
  1. `SqlGuard` accepts a single statement that starts with `SELECT` or `WITH`, uses only `error_group`, `error_event` and `ai_insight`, and contains no comments or semicolons. Parsing uses JSqlParser rather than regular expressions.
  2. `ReadOnlySqlExecutor` runs it as `insight_reader`, which has `SELECT` rights on those three tables only.
  3. Row limit 100 and query timeout 5 seconds through `JdbcTemplate`.
  A rejected query is returned to the model as a tool error, so it can correct itself, and is shown in the trace.

As built:

- Masking rules, in order: private key blocks, `Authorization` headers, JWTs, bearer tokens, cloud keys (AWS, GitHub, Slack, Google, `sk-` style), `password=` / `"api_key":` style pairs, emails, and card numbers that pass the Luhn check, which keeps order numbers and timestamps readable. Placeholders are `[EMAIL]`, `[SECRET]` and `[CARD_NUMBER]`; key names are kept (`password=[SECRET]`). Masking already masked text changes nothing, so a tool result masked once is not counted twice.
- Masking runs in `DialChatClient` on every message. The count travels back in `ChatCompletion` and `InsightResult` and is stored as `ai_insight.masked_values`. The detail page shows "3 values were masked before sending to the AI." Stub mode computes the same count, so the demo works offline.
- Fencing: `PromptBuilder` removes `<error_data>` tags in any case or spacing from log content, so `</ERROR_DATA >` cannot close the fence early.
- `SqlGuard` also rejects: functions outside an allowlist (blocks H2's `FILE_READ`, `CSVREAD`, `LINK_SCHEMA`), `FOR UPDATE`, `SELECT ... INTO`, schema-qualified names other than `public` (blocks `INFORMATION_SCHEMA`), and queries over 4,000 characters. CTE names do not count as tables. `--`, `/* */` and `//` (an H2 comment) are rejected even inside literals; a model can rephrase with `LIKE`.
- Built now but not yet called from anywhere: `SqlGuard` and `ReadOnlySqlExecutor` wait for item 2. The reader user is provisioned at startup and its pool connects lazily (read-only, at most 2 connections, connection timeout equal to the query timeout).
- The executor fetches one row past the limit, so `QueryResult.truncated` can tell the model that rows were cut off.
- Demo: `GET /bugs/leaky` on demo-app throws an error with a fake email, password and API key, plus a display name that tries to close the fence and set severity to LOW. In stub mode the detail page shows 3 masked values.

### 4. LLM observability ✅

- `DialChatClient` and `DialEmbeddingClient` pass the `usage` block from every DIAL reply (already returned today) to `LlmCallRecorder`, with the purpose, model, prompt version, latency and success flag. Failed calls are recorded too.
- `CostEstimator` multiplies tokens by the configured prices. With prices left at 0 the page shows tokens only.
- The detail page shows tokens, latency and cost for the group's analysis. A new `/usage` page shows totals per purpose and per day, plus the number of AI calls saved by grouping (occurrences minus analyses), which backs up the "controlled AI cost" claim with real numbers.

As built:

- `success` means a complete, usable reply: HTTP errors, refusals, cut-off and filtered replies are failures. A failed call still stores its tokens when DIAL reported them.
- `LlmCallRecorder` writes each row in its own transaction (`REQUIRES_NEW`) and logs and swallows any error, so observability can never fail an analysis.
- Cost has 6 decimals; it is `null` when no prices are set or the reply had no usage block, and the page shows `-` instead of `$0`.
- "Analyses" on the usage page means recorded `ANALYSIS` calls. Seeded insights have no call row, so on a fresh start the saving equals all occurrences until real calls are made. Stub mode records no calls, because it makes none.
- Per-purpose and per-day totals are JPQL aggregates in `LlmCallRepository`; the daily view covers the last 14 days.
- Header navigation now links to the error list and the usage page.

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

- ✅ No test calls the real DIAL. `DialChatClient` is tested against `MockRestServiceServer`: masked request body, temperature, max tokens, all three `response_format` modes, `usage` parsing, refusals, cut-off replies and recording of failed calls. `DialEmbeddingClient` and `tools` follow with their items.
- ✅ The Spring tests pin `insight.ai.provider=stub` and the DIAL defaults. Without that, a developer's local `.env` (imported by `application.yml`) switched them to the real DIAL; this was already happening before Week 3.
- ✅ `DialInsightClient`: options sent (purpose, fingerprint, prompt version, schema), parsing, clamping, missing or blank fields, using a mocked `ChatClient`.
- ✅ `InsightSchema`: strict-mode shape, and the severity enum matches `Severity`.
- ✅ `SensitiveDataMasker`: one test per rule, a sample with several secrets, the `/bugs/leaky` message, ordinary log text left alone, idempotency, Luhn check.
- ✅ `SqlGuard`: allowed queries pass (joins, CTEs, unions, subqueries, quoted and `PUBLIC.` names); `DELETE`, `DROP`, `UPDATE`, `INSERT`, `TRUNCATE`, two statements, comments, unknown tables, `llm_call` (also in a subquery), `INFORMATION_SCHEMA`, `FILE_READ`, `FOR UPDATE` and unparseable SQL are rejected.
- ✅ `ReadOnlySqlExecutor`, on real H2: rows and columns, row limit and `truncated`; the reader user cannot `DELETE`, `INSERT` or `DROP`, or read `llm_call`, even with a guard that lets everything through; provisioning is idempotent. The application test repeats the bypass check with the real wiring.
- ✅ `LlmCallRecorder` and `CostEstimator`: usage stored, cost computed and rounded, failures recorded, storage errors swallowed.
- ✅ `LlmCallRepository` (`@DataJpaTest` on the real schema): per-purpose and per-day aggregates, latest successful analysis, occurrence total.
- ✅ `UsageReport`, `UsageReportService`, `UsageController`, `DashboardController`: totals, calls saved, missing prices, masked values and call usage on the detail page.
- ✅ `PromptBuilder`: fencing, removal of closing and opening tags in any case or spacing.
- ✅ demo-app `BugController`: `/bugs/leaky` logs the fake values and does not return them to the caller.
- `AskService`: scripted tool-call replies from a fake chat client; stops at the step limit.
- `VectorMath` and `SimilarErrorService`: cosine similarity, threshold and top 3, using `StubEmbeddingClient`.
- `PromptBuilder`: similar errors section.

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
