package com.epam.loganalyser.server;

import com.epam.loganalyser.server.ai.AiProperties;
import com.epam.loganalyser.server.ai.stub.StubInsightClient;
import com.epam.loganalyser.server.domain.AiInsightRepository;
import com.epam.loganalyser.server.domain.ErrorEventRepository;
import com.epam.loganalyser.server.domain.ErrorGroupRepository;
import com.epam.loganalyser.server.domain.GroupStatus;
import com.epam.loganalyser.server.guard.sql.QueryResult;
import com.epam.loganalyser.server.guard.sql.ReadOnlySqlExecutor;
import com.epam.loganalyser.server.guard.sql.SqlExecutionException;
import com.epam.loganalyser.server.guard.sql.SqlGuard;
import com.epam.loganalyser.server.guard.sql.SqlGuardProperties;
import com.epam.loganalyser.server.guard.sql.ValidatedQuery;
import com.epam.loganalyser.server.config.SqlGuardConfig;
import com.epam.loganalyser.server.ingest.ErrorEventRequest;
import com.epam.loganalyser.server.ingest.ErrorIngestionService;
import com.epam.loganalyser.server.ingest.IngestResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

/**
 * Settings are pinned here because a developer's local {@code .env} is imported too and would otherwise switch the
 * test to the real DIAL. Inlined test properties take precedence over it.
 */
@SpringBootTest(properties = {
        "insight.ai.provider=stub",
        "DIAL_TEMPERATURE=0.1",
        "DIAL_MAX_TOKENS=800",
        "DIAL_RESPONSE_FORMAT=json_schema",
        "DIAL_PRICE_INPUT_PER_1K=0",
        "DIAL_PRICE_OUTPUT_PER_1K=0",
        "INSIGHT_READER_PASSWORD="
})
@DirtiesContext
class InsightsServerApplicationTests {

    @Autowired
    private ErrorGroupRepository groupRepository;
    @Autowired
    private ErrorEventRepository eventRepository;
    @Autowired
    private AiInsightRepository insightRepository;
    @Autowired
    private ErrorIngestionService ingestionService;
    @Autowired
    private AiProperties aiProperties;
    @Autowired
    private ReadOnlySqlExecutor readOnlySqlExecutor;
    @Autowired
    private SqlGuardProperties sqlGuardProperties;
    @Autowired
    private SqlGuardConfig.ReaderDataSource readerDataSource;

    @Test
    void loadsSeedData() {
        assertThat(groupRepository.count()).isGreaterThanOrEqualTo(8);
        assertThat(eventRepository.count()).isGreaterThanOrEqualTo(50);
        assertThat(insightRepository.findByFingerprint("2ddd0d490ceff7d9")).isPresent();
    }

    @Test
    void newErrorIsAnalysedInTheBackgroundAndRepeatsAreCounted() {
        ErrorEventRequest request = new ErrorEventRequest("demo-app", "BugController",
                Instant.parse("2026-12-11T10:00:00Z"), "ERROR", "Checkout failed",
                "java.lang.NullPointerException",
                "java.lang.NullPointerException: cart is null\n\tat com.demo.BugController.npe(BugController.java:20)",
                null, null);

        IngestResult first = ingestionService.ingest(request);
        IngestResult second = ingestionService.ingest(request);

        assertThat(first.newGroup()).isTrue();
        assertThat(second.newGroup()).isFalse();
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertThat(groupRepository.findById(first.fingerprint()).orElseThrow().getStatus())
                        .isEqualTo(GroupStatus.ANALYZED));
        assertThat(groupRepository.findById(first.fingerprint()).orElseThrow().getOccurrences()).isEqualTo(2);
        assertThat(insightRepository.findByFingerprint(first.fingerprint()).orElseThrow().getModel())
                .isEqualTo(StubInsightClient.MODEL);
    }

    @Test
    void storesHowManyValuesWereMaskedForAnErrorWithSecrets() {
        IngestResult result = ingestionService.ingest(new ErrorEventRequest("demo-app", "AccountService",
                Instant.parse("2026-12-17T10:00:00Z"), "ERROR", "Request GET /bugs/leaky failed",
                "java.lang.IllegalArgumentException",
                "java.lang.IllegalArgumentException: Login failed for jane.doe@example.com with password=Winter2026!\n"
                        + "\tat com.demo.AccountService.login(AccountService.java:30)",
                null, null));

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertThat(insightRepository.findByFingerprint(result.fingerprint()))
                        .hasValueSatisfying(insight -> assertThat(insight.getMaskedValues()).isEqualTo(2)));
    }

    @Test
    void bindsAiDefaultsFromApplicationYml() {
        assertThat(aiProperties.dial().temperature()).isEqualTo(0.1);
        assertThat(aiProperties.dial().maxTokens()).isEqualTo(800);
        assertThat(aiProperties.dial().responseFormat()).isEqualTo(AiProperties.ResponseFormat.JSON_SCHEMA);
        assertThat(aiProperties.pricing().inputPer1k()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void readOnlyExecutorQueriesSeedDataAsTheReaderUser() {
        QueryResult result = readOnlySqlExecutor.execute("SELECT fingerprint FROM error_group");

        assertThat(result.rows()).isNotEmpty();
    }

    @Test
    void theCountingQueriesThatTheAskPromptRecommendRunOnTheRealSchema() {
        assertThat(readOnlySqlExecutor.execute(
                "SELECT COUNT(*) AS events FROM error_event WHERE occurred_at >= DATEADD('DAY', -7, CURRENT_TIMESTAMP)")
                .rows()).hasSize(1);
        assertThat(readOnlySqlExecutor.execute("SELECT SUM(occurrences) AS total FROM error_group").rows())
                .hasSize(1);
    }

    @Test
    void theGrowthQueryFromTheFirstAskTraceRuns() {
        // The query the model wrote once it had found that error_event has no occurrences column
        QueryResult result = readOnlySqlExecutor.execute("""
                WITH recent_errors AS (SELECT fingerprint, COUNT(*) AS recent_occurrences FROM error_event
                  WHERE occurred_at >= DATEADD('DAY', -7, CURRENT_TIMESTAMP) GROUP BY fingerprint),
                previous_errors AS (SELECT fingerprint, COUNT(*) AS previous_occurrences FROM error_event
                  WHERE occurred_at < DATEADD('DAY', -7, CURRENT_TIMESTAMP)
                  AND occurred_at >= DATEADD('DAY', -14, CURRENT_TIMESTAMP) GROUP BY fingerprint)
                SELECT r.fingerprint, COALESCE(r.recent_occurrences, 0) AS recent_occurrences,
                  COALESCE(p.previous_occurrences, 0) AS previous_occurrences,
                  (COALESCE(r.recent_occurrences, 0) - COALESCE(p.previous_occurrences, 0)) AS growth
                FROM recent_errors r LEFT JOIN previous_errors p ON r.fingerprint = p.fingerprint
                ORDER BY growth DESC LIMIT 5
                """);

        assertThat(result.columns()).contains("GROWTH");
    }

    @Test
    void occurrencesIsNotAColumnOfErrorEvent() {
        // The mistake from the first trace: this must fail, so the model has to correct it
        assertThatThrownBy(() -> readOnlySqlExecutor.execute("SELECT SUM(occurrences) FROM error_event"))
                .isInstanceOf(SqlExecutionException.class)
                .hasMessageContaining("OCCURRENCES");
    }

    @Test
    void readerUserCannotWriteEvenIfTheGuardIsBypassed() {
        SqlGuard bypassed = new SqlGuard(sqlGuardProperties) {
            @Override
            public ValidatedQuery check(String sql) {
                return new ValidatedQuery(sql, Set.of());
            }
        };
        ReadOnlySqlExecutor executor = new ReadOnlySqlExecutor(bypassed, readerDataSource.dataSource(),
                sqlGuardProperties);
        long groups = groupRepository.count();

        assertThatThrownBy(() -> executor.execute("DELETE FROM error_group")).isInstanceOf(SqlExecutionException.class);
        assertThatThrownBy(() -> executor.execute("SELECT * FROM llm_call")).isInstanceOf(SqlExecutionException.class);
        assertThat(groupRepository.count()).isEqualTo(groups);
    }
}
