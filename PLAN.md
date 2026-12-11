# Implementation plan: POC skeleton (Weeks 1 and 2)

Scope for the 11 December demo: one working path from a captured error to an AI explanation on the dashboard. Source of truth for the concept: [docs/POC-Overview.md](docs/POC-Overview.md).

## Build and git

- Branch `feature/poc-skeleton`, one commit per step.
- Maven multi-module, Java 21, Spring Boot 3.5.16, Maven Wrapper (`mvnw`).
- groupId `com.epam.loganalyser`; modules `log-insight-lib`, `insights-server`, `demo-app`.

```
ai-log-analyser/
├── pom.xml               parent, packaging pom
├── mvnw, mvnw.cmd, .mvn/
├── log-insight-lib/      plain jar, Logback appender, no Spring
├── insights-server/      Spring Boot, port 8080
├── demo-app/             Spring Boot, port 8081, uses log-insight-lib
├── data/                 schema.sql and seed.sql, loaded by the server
└── docs/
```

## Modules and packages

| Module | Package | Classes |
| --- | --- | --- |
| log-insight-lib | `com.epam.loganalyser.lib` | `InsightAppender`, `ErrorEventPayload`, `PayloadMapper`, `InsightSender`, `HttpInsightSender` |
| insights-server | `com.epam.loganalyser.server.domain` | `ErrorGroup`, `ErrorEvent`, `AiInsight`, `GroupStatus`, `Severity`, repositories |
| | `com.epam.loganalyser.server.fingerprint` | `Fingerprinter` |
| | `com.epam.loganalyser.server.ingest` | `ErrorIngestionService`, `ErrorEventRequest`, `IngestResult`, `NewErrorGroupEvent` |
| | `com.epam.loganalyser.server.analysis` | `AnalysisService` (background and on-demand AI analysis) |
| | `com.epam.loganalyser.server.ai` | `InsightClient`, `ErrorContext`, `InsightResult`, `InsightException`, `PromptBuilder`, `AiProperties` |
| | `com.epam.loganalyser.server.ai.dial` | `DialInsightClient` |
| | `com.epam.loganalyser.server.ai.stub` | `StubInsightClient` |
| | `com.epam.loganalyser.server.web.api` | `ErrorEventController` (`POST /api/events`), `InsightPreviewController` (`POST /api/insights/preview`) |
| | `com.epam.loganalyser.server.web.dashboard` | `DashboardController` (list, detail, Analyze now) |
| demo-app | `com.epam.loganalyser.demo` | `BugController`, `GlobalExceptionHandler`, `logback-spring.xml` |

## Behaviour

- **Appender:** captures only ERROR events with an exception. Sends them on one background thread with a bounded queue and drops events when the queue is full. Never throws into the host app.
- **Fingerprint:** SHA-256 of app name + exception class + top 5 stack frames with line numbers removed, first 16 hex characters.
- **Ingestion:** saves the event and creates or updates its group. Only a new fingerprint triggers analysis, which runs asynchronously.
- **AI client:** `insight.ai.provider=stub|dial`, default `stub`.
  - DIAL: `POST {DIAL_URL}/openai/deployments/{DIAL_MODEL}/chat/completions?api-version={DIAL_API_VERSION}` with the `Api-Key` header. Settings come from env vars or `../.env`.
  - On success the group becomes `ANALYZED`; on failure, `ANALYSIS_FAILED`.
- **Dashboard:** list of groups by last seen; detail page with summary, root cause, suggested fix, severity, confidence, model and analysis time.
- **Preview API:** `POST /api/insights/preview` returns the AI insight as JSON without storing anything. Sample requests are in `docs/demo-requests.http`.

## Unit tests (JUnit 5)

- Library: appender filtering, payload mapping.
- Server: fingerprint stability, ingestion calls the AI only for new groups, DIAL client against `MockRestServiceServer`, stub client, analysis status changes, dashboard `@WebMvcTest`, context load with seed data.
- Demo app: a bug endpoint returns 500 and logs the error.
- No test calls the real DIAL.

## Steps

1. Parent POM, Maven Wrapper, module skeletons
2. Library appender and tests
3. Server domain, fingerprinting, ingestion and tests
4. AI clients, analysis, preview API and tests
5. Dashboard
6. Demo app
7. README run instructions

## Out of scope this week

Masking, Ask your errors (natural language to SQL), ticket drafts, live dashboard updates, PostgreSQL. Planned for Week 3.
