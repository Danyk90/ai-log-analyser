# Project instructions (temporary)

Working notes for the AI Log Insight POC. Source of truth for scope and plan: [POC-Overview.md](POC-Overview.md).

## Project

AI Log Insight is a Java POC built for the company's AI upskilling initiative. It runs over a 3-week plan with a weekly demo of up to 5 minutes.

## What it is

- A Logback appender library captures ERROR events from Java apps.
- An insights server fingerprints and groups errors, then calls an LLM through EPAM DIAL in real time to explain each new error (summary, root cause, suggested fix, severity).
- Everything is stored in a SQL database and shown on a dashboard.

## Stack

- Java 21, Spring Boot 3
- Maven multi-module: `log-insight-lib`, `insights-server`, `demo-app`
- Spring AI or Spring RestClient calling EPAM DIAL (Azure OpenAI-style API)
- H2 with JPA (PostgreSQL-compatible schema)
- Thymeleaf dashboard, JUnit 5 tests
- EPAM CodeMie CLI as the coding assistant
- Repo: https://github.com/Danyk90/ai-log-analyser

## Weekly plan

### Weeks 1 and 2: concept and core functionality (demo on 11 December)

Weeks 1 and 2 are presented together. The scope is deliberately limited to one working path, and unfinished or unpolished parts are acceptable.

- Concept: problem, target user, AI capabilities through DIAL, SQL data source
- Repo skeleton with the three Maven modules
- Appender captures ERROR events and sends them asynchronously
- Server groups errors by fingerprint and calls DIAL once per new error
- Basic dashboard: list page and detail page with the AI explanation
- Demo covers completed work, challenges and next steps

### Week 3: final demo of the complete POC

Goal: present the complete product POC, its architecture, its functionality and the key lessons learned, in 5 minutes or less.

- Ask your errors: natural-language questions turned into read-only SQL over the error tables
- Similar past errors and their fixes added to the AI prompt
- Multi-step reasoning flow: classify, analyse root cause, suggest fix, draft ticket
- Jira ticket draft; GitHub link to recent commits as a stretch goal
- Masking of secrets and personal data before calling DIAL; live dashboard updates
- Final presentation updated and attached to Jira; code and run instructions in the repo

## Working rules

- Code must fit this structure; state the module and package for each new file.
- Keep scope demo-sized; flag anything too big for the current week.
- Never commit real API keys or production logs; read `DIAL_API_KEY` from the environment.
- Demo updates stay under 5 minutes: completed work, challenges, next steps.
- Update the "current week" line below at the end of each week.

**Current week:** 2 (core functionality demo on 11 December)
