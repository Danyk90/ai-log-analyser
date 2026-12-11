# ai-log-analyser

AI Log Insight: a plug-in Java library and dashboard that catches application errors as they happen and uses AI (through EPAM DIAL) to explain them and suggest fixes.

See the [POC overview](docs/POC-Overview.md) for the concept, architecture and tech stack, and [PLAN.md](PLAN.md) for the current implementation plan.

## Modules

| Module | What it does |
| --- | --- |
| `log-insight-lib` | Logback appender. Captures ERROR events with an exception and posts them to the server in the background. |
| `insights-server` | Groups errors by fingerprint, asks the AI once per new group, stores everything in H2 and serves the dashboard. Port 8080. |
| `demo-app` | Sample service with bug endpoints that produce errors through `log-insight-lib`. Port 8081. |

## Prerequisites

- Java 21
- Nothing else: the Maven Wrapper (`mvnw`, `mvnw.cmd`) downloads Maven on first use.

## Build and test

```bash
./mvnw clean verify          # Windows: mvnw.cmd clean verify
```

Tests never call DIAL, so they run offline and without a key.

## Run

```bash
./mvnw package -DskipTests
java -jar insights-server/target/insights-server-0.1.0-SNAPSHOT.jar
java -jar demo-app/target/demo-app-0.1.0-SNAPSHOT.jar      # second terminal
```

Run both commands from the repo root. Open the dashboard at http://localhost:8080. The server starts with the demo data from `data/` (8 error groups, 4 already analysed).

### Stub or DIAL

The server uses a **stub** AI client by default: it returns a canned answer labelled `stub` and makes no network calls.

To use the real LLM, copy `.env.example` to `.env` in the repo root and fill in your DIAL values with `INSIGHT_AI_PROVIDER=dial`. The server reads `.env` on startup; environment variables with the same names work too. With `dial` set, the server refuses to start if `DIAL_URL`, `DIAL_API_KEY` or `DIAL_MODEL` is missing.

## Demo flow

1. Open http://localhost:8080 and show the seeded error groups.
2. Open an `ANALYZED` group to show the summary, root cause, suggested fix, severity, model and analysis time.
3. Open a `NEW` group and click **Analyze now**. This makes a live AI call.
4. Call http://localhost:8081/bugs/npe. A new group appears on the dashboard and is analysed in the background (refresh after a few seconds).
5. Call it again. The count goes up and the AI is not called again.

Other bugs: `/bugs/index`, `/bugs/illegal-state`, `/bugs/timeout`. Ready-made requests, including the AI preview below, are in [docs/demo-requests.http](docs/demo-requests.http).

## API

| Endpoint | Purpose |
| --- | --- |
| `POST /api/events` | Receives a captured error from `log-insight-lib` |
| `POST /api/insights/preview` | Explains an error with the AI and returns the JSON without storing it |
| `GET /` and `GET /errors/{fingerprint}` | Dashboard list and detail pages |
| `/h2-console` | H2 console, JDBC URL `jdbc:h2:mem:loginsight`, user `sa`, no password |

## Adding the library to another service

Add the `log-insight-lib` dependency and an appender to `logback-spring.xml`:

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

Only ERROR events with an exception are sent. If the server is down or the queue is full, events are dropped and the service is not affected.
