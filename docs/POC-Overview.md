# AI Log Insight — POC Overview

2026-12-09 · Danial

## Overview

AI Log Insight is a plug-in Java library and dashboard that catches application errors as they happen and uses AI to explain them and suggest fixes.

**Problem statement.** Production errors are buried in log noise. Developers lose time finding the error, reading the stack trace and working out the cause before they can raise a ticket or fix it.

**Expected value.**

- Shorter time from error to diagnosis: each new error arrives already explained
- Less noise: repeated errors are grouped into one entry with a count
- Controlled AI cost: AI is called once per new error type, not per log line
- Reusable: any Java or Spring service can add the library as one dependency

**Solution.**

- **Library:** a Logback appender added as one dependency. Normal logging is unchanged; only ERROR events with an exception are captured and sent asynchronously.
- **Insights server:** groups repeated errors by fingerprint and sends each new error once to an LLM through EPAM DIAL.
- **Dashboard:** shows each error with a summary, likely root cause, suggested fix and severity, so a developer can raise a ticket or act on it.

```mermaid
flowchart LR
    A["Demo app<br/>+ log-insight-lib"] -- errors --> B["Insights server<br/>fingerprint, AI call"]
    B -- new only --> C["EPAM DIAL<br/>LLM gateway"]
    B -- saves --> D["H2 database<br/>error groups, insights"]
    D -- reads --> E["Dashboard<br/>list and detail pages"]
```

The library sends errors to the insights server; only new fingerprints go to DIAL, and the dashboard reads the stored insights.

## Target users and scenario

The primary user is a developer or on-call engineer responsible for a Java service.

1. The service throws an exception (for example a NullPointerException in order checkout).
2. The library captures it and sends it to the insights server in the background.
3. The server calls the AI through DIAL in real time and stores the explanation in the SQL database.
4. The developer opens the dashboard, sees the error with its summary, root cause and suggested fix, and raises a ticket or fixes it.
5. A team lead asks a question in plain English, such as "Which errors grew most this week?", and gets an answer from the error database.

## AI capabilities and DIAL interaction

The application calls the AI at runtime through EPAM DIAL; AI is part of the product, not only a coding aid.

| Capability | Trigger | Input sent to DIAL | Output |
| --- | --- | --- | --- |
| Error explanation | A new error fingerprint arrives | Exception, message, stack trace | Summary, root cause, suggested fix |
| Severity rating | Same call | Same input | Severity (low to critical) and confidence |
| Ticket draft | Developer clicks Create ticket | Error group and its AI insight | Jira-ready title and description |
| Ask your errors (natural language to SQL) | Question typed on the dashboard | Question + database schema | Read-only SQL, run on the database, answer shown as a table |

Guardrails: only new fingerprints are sent, secrets and personal data are masked before sending, and generated SQL runs on a read-only connection limited to the error tables.

## Data inputs and data source

The SQL database is the POC's data source: captured errors and AI insights are stored there, and the Ask your errors feature queries it.

| Table | Key columns | Filled by |
| --- | --- | --- |
| `error_event` | id, app_name, occurred_at, level, message, exception_class, stack_trace, fingerprint | Library, per captured error |
| `error_group` | fingerprint, app_name, exception_class, first_seen, last_seen, occurrences, status | Server, grouping logic |
| `ai_insight` | fingerprint, summary, root_cause, suggested_fix, severity, confidence, model, created_at | Server, after the DIAL call |

Demo data to prepare:

- `schema.sql` and `seed.sql` with about 50 error events across 3 sample services
- `sample-errors.csv` with realistic stack traces (NPE, SQL syntax, timeout, index out of bounds) to load or replay
- Bug endpoints in `demo-app` to produce new errors live during the demo

## Technology stack

The POC is a Java 21 and Spring Boot 3 build, with EPAM DIAL as the only AI entry point.

| Layer | Choice | Purpose |
| --- | --- | --- |
| Language | Java 21 | Runtime for all modules |
| Framework | Spring Boot 3 | Server, REST API, configuration |
| Build | Maven multi-module | `log-insight-lib`, `insights-server`, `demo-app` |
| Log capture | Custom Logback appender | Captures ERROR events without changing normal logging |
| AI gateway | EPAM DIAL | Single, governed API to the LLM (Azure OpenAI-style requests) |
| AI client | Spring AI (Azure OpenAI starter); Spring RestClient as fallback | Calls DIAL and maps the reply to a Java record |
| Storage | H2 + Spring Data JPA | SQL data source for errors, AI insights and Ask your errors; same schema runs on PostgreSQL |
| Dashboard | Thymeleaf | Server-rendered list and detail pages |
| Testing | JUnit 5 | Unit tests per step |
| AI coding assistant | EPAM CodeMie CLI | Scaffolding, code generation and tests |
| Source control | Git repository `ai-log-analyser` | One commit per completed step |
