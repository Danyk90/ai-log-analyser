package com.epam.loganalyser.server.domain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the JPQL aggregations against H2 with the real schema, since they cannot be checked without a database.
 */
@DataJpaTest
class LlmCallRepositoryTest {

    private static final String FINGERPRINT = "2ddd0d490ceff7d9";
    private static final LocalDateTime DAY_1 = LocalDateTime.of(2026, 12, 16, 9, 0);
    private static final LocalDateTime DAY_2 = LocalDateTime.of(2026, 12, 17, 9, 0);

    @Autowired
    private LlmCallRepository repository;
    @Autowired
    private ErrorGroupRepository groupRepository;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
        repository.saveAll(List.of(
                call(LlmPurpose.ANALYSIS, 1000, 200, 1000, "0.002000", true, DAY_1),
                call(LlmPurpose.ANALYSIS, 500, 100, 3000, "0.001000", true, DAY_2),
                call(LlmPurpose.ANALYSIS, null, null, 200, null, false, DAY_2.plusHours(1)),
                call(LlmPurpose.EMBEDDING, 50, null, 100, null, true, DAY_2)));
    }

    @Test
    void summarizesByPurpose() {
        List<LlmUsageByPurpose> rows = repository.summarizeByPurpose();

        assertThat(rows).extracting(LlmUsageByPurpose::purpose)
                .containsExactly(LlmPurpose.ANALYSIS, LlmPurpose.EMBEDDING);
        LlmUsageByPurpose analysis = rows.getFirst();
        assertThat(analysis.calls()).isEqualTo(3);
        assertThat(analysis.failedCalls()).isEqualTo(1);
        assertThat(analysis.promptTokens()).isEqualTo(1500);
        assertThat(analysis.completionTokens()).isEqualTo(300);
        assertThat(analysis.estimatedCostUsd()).isEqualByComparingTo("0.003");
        assertThat(analysis.averageLatencyMs()).isEqualTo(1400.0);
        LlmUsageByPurpose embedding = rows.get(1);
        assertThat(embedding.completionTokens()).isZero();
        assertThat(embedding.estimatedCostUsd()).isNull();
    }

    @Test
    void summarizesByDayNewestFirst() {
        List<LlmUsageByDay> rows = repository.summarizeByDaySince(DAY_1.toLocalDate().atStartOfDay());

        assertThat(rows).extracting(LlmUsageByDay::day)
                .containsExactly(LocalDate.of(2026, 12, 17), LocalDate.of(2026, 12, 16));
        assertThat(rows.getFirst().calls()).isEqualTo(3);
        assertThat(rows.getFirst().totalTokens()).isEqualTo(650);
        assertThat(rows.get(1).estimatedCostUsd()).isEqualByComparingTo("0.002");
    }

    @Test
    void dailySummaryStartsAtTheGivenTime() {
        assertThat(repository.summarizeByDaySince(DAY_2.toLocalDate().atStartOfDay()))
                .extracting(LlmUsageByDay::day)
                .containsExactly(LocalDate.of(2026, 12, 17));
    }

    @Test
    void findsTheLatestSuccessfulAnalysisOfAGroup() {
        assertThat(repository.findFirstByFingerprintAndPurposeAndSuccessTrueOrderByCreatedAtDesc(
                FINGERPRINT, LlmPurpose.ANALYSIS))
                .hasValueSatisfying(call -> assertThat(call.getLatencyMs()).isEqualTo(3000));
    }

    @Test
    void countsCallsByPurpose() {
        assertThat(repository.countByPurpose(LlmPurpose.ANALYSIS)).isEqualTo(3);
        assertThat(repository.countByPurpose(LlmPurpose.ASK)).isZero();
    }

    @Test
    void sumsOccurrencesOfAllGroups() {
        long expected = groupRepository.findAll().stream().mapToLong(ErrorGroup::getOccurrences).sum();

        assertThat(groupRepository.sumOccurrences()).isEqualTo(expected).isPositive();
    }

    private static LlmCall call(LlmPurpose purpose, Integer promptTokens, Integer completionTokens, int latencyMs,
                                String cost, boolean success, LocalDateTime at) {
        return new LlmCall(purpose, FINGERPRINT, "gpt-test", "insight-v2", promptTokens, completionTokens,
                latencyMs, cost == null ? null : new BigDecimal(cost), success, at);
    }
}
