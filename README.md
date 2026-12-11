# AI Log Insight

**Errors that explain themselves.** AI Log Insight captures exceptions from Java services as they happen, groups repeats, and uses a large language model through **EPAM DIAL** to explain each new error: what went wrong, the likely root cause, a suggested fix and how severe it is.

![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F)
![EPAM DIAL](https://img.shields.io/badge/AI%20gateway-EPAM%20DIAL-1F3864)
![Status](https://img.shields.io/badge/status-proof%20of%20concept-blue)

## Why

Production errors are buried in log noise, the same failure repeats hundreds of times, and stack traces take time and experience to read. AI Log Insight puts an AI step between the moment an error happens and the moment a developer looks at it, so each new error arrives already explained.

- **Faster diagnosis:** every new error type comes with a summary, root cause and fix.
- **Less noise:** repeats are grouped into one entry with a count.
- **Controlled AI cost:** the model is called once per new error type, never per log line.
- **Drop-in:** any Java service adds one dependency and a few lines of logging configuration. No code changes, no AI credentials in the service.

## How it works

```mermaid
flowchart LR
    A["Java service<br/>+ log-insight-lib"] -- "ERROR events<br/>(async)" --> B["Insights server<br/>POST /api/events"]
    B --> C{"New error<br/>type?"}
    C -- "no" --> D["Count +1"]
    C -- "yes" --> E["AI analysis"]
    E <--> F["EPAM DIAL<br/>chat completions"]
    D --> G[("SQL database")]
    E --> G
    G --> H["Dashboard"]
    H -. "Analyze now" .-> E
```

1. **Capture.** A Logback appender in the service picks up `ERROR` events that carry an exception and sends them to the insights server from a background thread.
2. **Group.** The server computes a fingerprint from the service name, exception type and top stack frames (ignoring IDs and line numbers), so the same bug is recognised every time it happens.
3. **Explain.** For a new error type, the server sends the exception and the relevant part of the stack trace to the LLM through DIAL and receives structured JSON: summary, root cause, suggested fix, severity and confidence.
4. **Review.** The dashboard lists error groups with their severity, count and last occurrence. A detail page shows the stack trace next to the AI's explanation, and **Analyze now** requests a fresh analysis on demand.

```mermaid
sequenceDiagram
    participant S as Java service
    participant L as log-insight-lib
    participant I as Insights server
    participant D as EPAM DIAL
    S->>L: log.error("Checkout failed", exception)
    L-)I: POST /api/events (background)
    I->>I: Store event, fingerprint, group
    alt New error type
        I-)D: Chat completion (system + user prompt)
        D--)I: JSON: summary, root cause, fix, severity
        I->>I: Store insight, mark ANALYZED
    else Known error type
        I->>I: Count +1, no AI call
    end
```

## Capabilities

| Capability | Details |
| --- | --- |
| **Real-time AI analysis** | Live request to the LLM through DIAL for each new error type; structured JSON output validated before it is stored |
| **Error grouping** | Stable fingerprints group repeated errors and keep AI calls to one per error type |
| **Resilient by design** | AI calls run in the background with timeouts; if the model is unavailable, the error is kept as `ANALYSIS_FAILED` and can be retried |
| **Dashboard** | Error groups with severity, counts and last occurrence; detail pages with the AI explanation, model and response time |
| **Plug-in library** | Logback appender with a bounded queue; the service is never slowed down or affected if the server is unavailable |
| **SQL data source** | Errors, groups and AI insights in a relational schema (H2 for the POC, PostgreSQL-compatible) |

## Roadmap

The proof of concept is delivered in three weekly iterations.

- [x] **Concept and core path:** capture library, grouping, live AI analysis through DIAL, dashboard
- [ ] **Similar past errors (RAG):** embeddings through DIAL and vector search (pgvector), adding known fixes of similar errors to the prompt
- [ ] **Ask your errors:** a simple agent that turns plain-English questions into read-only SQL over the error data
- [ ] **Multi-step analysis:** classify, find the root cause, suggest a fix, then draft a Jira ticket
- [ ] **Guardrails:** masking of secrets and personal data before calling the model; table allowlist and row limits for generated SQL
- [ ] **Quality and cost controls:** low temperature and max-token limits, an evaluation set of known errors, live dashboard updates

## Getting started

### Prerequisites

- Java 21
- Access to EPAM DIAL: endpoint, API key and a chat model deployment

The Maven Wrapper (`mvnw`, `mvnw.cmd`) downloads Maven on first use.

### Configure DIAL

Set these environment variables for the insights server. Keep the key out of source control; in shared environments, inject it from a secrets manager.

| Variable | Example | Description |
| --- | --- | --- |
| `INSIGHT_AI_PROVIDER` | `dial` | AI provider used for analysis |
| `DIAL_URL` | `https://<your-dial-host>` | DIAL base URL, without `/openai/...` |
| `DIAL_API_KEY` | | Your DIAL API key |
| `DIAL_MODEL` | `gpt-4o` | Chat model deployment name |
| `DIAL_API_VERSION` | `2024-10-21` | API version sent as `api-version` |

The server checks the DIAL settings at startup and refuses to start if one is missing.

### Build and run

```bash
./mvnw clean verify                     # build and run all tests (Windows: mvnw.cmd)

java -jar insights-server/target/insights-server-0.1.0-SNAPSHOT.jar
java -jar demo-app/target/demo-app-0.1.0-SNAPSHOT.jar     # second terminal
```

Run both from the repository root, then open the dashboard at **http://localhost:8080**. The server starts with demo data from [`data/`](data/): 50 errors in 8 groups across three sample services. Tests don't call DIAL and run offline.

## Demo walkthrough

1. Open the dashboard and show the seeded error groups.
2. Open an `ANALYZED` group: summary, root cause, suggested fix, severity, model and response time.
3. Open a `NEW` group and click **Analyze now** for a live AI call.
4. Call http://localhost:8081/bugs/npe. A new group appears and is analysed in the background.
5. Call it again: the count rises and the AI is not called again.

More bugs: `/bugs/index`, `/bugs/illegal-state`, `/bugs/timeout`. Ready-made requests are in [`docs/demo-requests.http`](docs/demo-requests.http).

## Add AI Log Insight to a service

**1. Add the dependency**

```xml
<dependency>
    <groupId>com.epam.loganalyser</groupId>
    <artifactId>log-insight-lib</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

**2. Register the appender** in `logback-spring.xml`

```xml
<appender name="INSIGHT" class="com.epam.loganalyser.lib.InsightAppender">
    <serverUrl>http://localhost:8080</serverUrl>
    <appName>order-service</appName>
</appender>

<root level="INFO">
    <appender-ref ref="CONSOLE"/>
    <appender-ref ref="INSIGHT"/>
</root>
```

Existing `log.error(..., exception)` calls are now captured. Only `ERROR` events with an exception leave the service; if the server is down or the queue is full, events are dropped and the service is unaffected.

## API

| Endpoint | Purpose |
| --- | --- |
| `POST /api/events` | Receives captured errors from `log-insight-lib` |
| `POST /api/insights/preview` | Explains an error with the AI and returns the result without storing it |
| `GET /` | Dashboard: error groups |
| `GET /errors/{fingerprint}` | Dashboard: error detail with the AI insight |
| `POST /errors/{fingerprint}/analyze` | Runs a new AI analysis for a group |

API errors are returned as RFC 9457 problem details: `502` when the AI model is unavailable, `404` for an unknown error group.

## Project structure

```
ai-log-analyser/
├── log-insight-lib/     Logback appender (plain Java, no Spring)
├── insights-server/     Spring Boot service, port 8080
│   ├── ingest/          receive, store and group errors
│   ├── fingerprint/     stable error fingerprints
│   ├── analysis/        background and on-demand AI analysis
│   ├── ai/              model client contract and prompts
│   │   └── dial/        EPAM DIAL chat completions client
│   ├── domain/          entities and repositories
│   └── web/             REST API and dashboard
├── demo-app/            sample shop service with bug endpoints, port 8081
├── data/                SQL schema, seed data and sample logs
└── docs/                concept and demo material
```

## Tech stack

Java 21 · Spring Boot 3.5 · Maven multi-module · Logback · EPAM DIAL · Spring Data JPA · H2 (PostgreSQL-compatible schema) · Thymeleaf · JUnit 5

## Documentation

- [POC overview](docs/POC-Overview.md): concept, scope, data and plan
- [Demo data](data/README.md): schema, seed data and sample logs
- [Demo requests](docs/demo-requests.http): ready-made HTTP requests
- [Week 2 implementation plan](docs/plans/week-2-implementation-plan.md): how the core path was planned and built
