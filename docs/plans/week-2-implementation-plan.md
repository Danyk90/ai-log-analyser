# Week 2 implementation plan: POC skeleton

**Status:** completed and merged to `main` (pull request #1, 11 December 2026).

Scope for the 11 December demo: one working path from a captured error to an AI explanation on the dashboard. Source of truth for the concept: [POC overview](../POC-Overview.md).

## Build and git

- Branch `feature/poc-skeleton`, one commit per step, merged through a reviewed pull request.
- Maven multi-module, Java 21, Spring Boot 3.5.16, Maven Wrapper (`mvnw`).
- groupId `com.epam.loganalyser`; modules `log-insight-lib`, `insights-server`, `demo-app`.

```
ai-log-analyser/
├── pom.xml               parent, packaging pom
├── mvnw, mvnw.cmd, .mvn/
├── log-insight-lib/      plain jar, Logback appender, no Spring
├── insights-server/      Spring Boot, port 8080
├── demo-app/             Spring Boot, port 8081, uses log-insight-lib
├── data/                 schema.sql, seed.sql and sample-logs.csv
└── docs/
```

## Modules and packages

| Module | Package | Classes |
| --- | --- | --- |
| log-insight-lib | `com.epam.loganalyser.lib` | `InsightAppender`, `ErrorEventPayload`, `PayloadMapper`, `InsightSender`, `HttpInsightSender` |
| insights-server | `com.epam.loganalyser.server.domain` | `ErrorGroup`, `ErrorEvent`, `AiInsight`, `GroupStatus`, `Severity`, `ErrorGroupNotFoundException`, repositories |
| | `com.epam.loganalyser.server.fingerprint` | `Fingerprinter` |
| | `com.epam.loganalyser.server.ingest` | `ErrorIngestionService`, `ErrorEventRequest`, `IngestResult`, `NewErrorGroupEvent` |
| | `com.epam.loganalyser.server.analysis` | `AnalysisService` (background and on-demand AI analysis), `AnalysisOutcome` |
| | `com.epam.loganalyser.server.ai` | `InsightClient`, `ErrorContext`, `InsightResult`, `InsightException`, `PromptBuilder`, `AiProperties` |
| | `com.epam.loganalyser.server.ai.dial` | `DialInsightClient` |
| | `com.epam.loganalyser.server.ai.stub` | `StubInsightClient` (offline AI client used by tests) |
| | `com.epam.loganalyser.server.web.api` | `ErrorEventController` (`POST /api/events`), `InsightPreviewController` (`POST /api/insights/preview`), `ApiExceptionHandler` |
| | `com.epam.loganalyser.server.web.dashboard` | `DashboardController` (list, detail, Analyze now), `DashboardExceptionHandler` |
| demo-app | `com.epam.loganalyser.demo.web` | `BugController`, `GlobalExceptionHandler` (logs unhandled errors for the appender) |
| | `com.epam.loganalyser.demo.shop` | `CheckoutService`, `StockAllocator`, `PaymentService`, `ShippingClient` (deliberate bugs) |

## Behaviour

- **Appender:** captures only ERROR events with an exception. Sends them on one background thread with a bounded queue and drops events when the queue is full. Never throws into the host app.
- **Fingerprint:** SHA-256 of app name + exception class + top 5 stack frames with line numbers removed, first 16 hex characters.
- **Ingestion:** saves the event and creates or updates its group. Only a new fingerprint triggers analysis, which runs asynchronously.
- **AI client:** `insight.ai.provider=dial` selects the DIAL client; settings come from environment variables.
  - DIAL: `POST {DIAL_URL}/openai/deployments/{DIAL_MODEL}/chat/completions?api-version={DIAL_API_VERSION}` with the `Api-Key` header.
  - The reply is validated JSON; on success the group becomes `ANALYZED` and an existing insight is updated in place.
  - Only AI failures (`InsightException`) mark the group `ANALYSIS_FAILED`; other exceptions propagate as bugs.
- **Dashboard:** list of groups by last seen; detail page with summary, root cause, suggested fix, severity, confidence, model and analysis time.
- **Preview API:** `POST /api/insights/preview` returns the AI insight as JSON without storing anything. Sample requests are in [`demo-requests.http`](../demo-requests.http).
- **Errors:** handled centrally. REST API: problem details with `502` when the AI is unavailable and `404` for an unknown group. Dashboard: the standard 404 page.

## Unit tests (JUnit 5)

- Library: appender filtering, payload mapping.
- Server: fingerprint stability, ingestion calls the AI only for new groups, DIAL client against `MockRestServiceServer`, offline AI client, analysis outcomes and in-place updates, dashboard `@WebMvcTest`, context load with seed data.
- Demo app: a bug endpoint returns 500 and logs the error.
- No test calls the real DIAL.

## Steps

- [x] 1. Parent POM, Maven Wrapper, module skeletons
- [x] 2. Library appender and tests
- [x] 3. Server domain, fingerprinting, ingestion and tests
- [x] 4. AI clients, analysis, preview API and tests
- [x] 5. Dashboard
- [x] 6. Demo app
- [x] 7. README run instructions
- [x] 8. Review fixes: packages by responsibility, central exception handling, explicit analysis outcome

## Next: Week 3

Out of scope for this week and planned for Week 3: similar past errors with embeddings and vector search (RAG), Ask your errors (natural language to SQL), multi-step analysis with Jira ticket drafts, data masking, temperature and max-token settings, live dashboard updates and PostgreSQL. See the roadmap in the [README](../../README.md#roadmap).
