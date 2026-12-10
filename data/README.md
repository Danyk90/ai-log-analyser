# Demo data

Fictional data for the AI Log Insight POC: three e-commerce services (`order-service`, `payment-service`, `inventory-service`) logging between 1 and 9 December 2026. No real logs are used.

| File | Contents |
| --- | --- |
| `schema.sql` | Tables `error_group`, `error_event` and `ai_insight` (H2 2.x and PostgreSQL) |
| `seed.sql` | 50 error events in 8 error groups; 4 groups already have AI insights, 4 are `NEW` and ready to analyse live |
| `sample-logs.csv` | Raw log feed of 75 lines (15 INFO, 10 WARN, 50 ERROR) with multi-line stack traces |

The CSV follows the columns `Timestamp, system_name, component, log_level, corr_id, user_ID, message`, plus `exception_class` and `stack_trace` for error lines. Its ERROR lines are the same events as in `seed.sql`; INFO and WARN lines show the noise the capture library filters out.

## Load the data

H2 with Spring Boot: put both files in `src/main/resources` and set

```yaml
spring:
  sql:
    init:
      mode: always
      schema-locations: classpath:schema.sql
      data-locations: classpath:seed.sql
  jpa:
    hibernate:
      ddl-auto: none
```

PostgreSQL:

```bash
psql -d ai_log_insight -f schema.sql -f seed.sql
```

## Example questions for "Ask your errors"

- Which service had the most errors this week?
- How many critical errors happened in the last 3 days?
- Which errors are still not analysed?
