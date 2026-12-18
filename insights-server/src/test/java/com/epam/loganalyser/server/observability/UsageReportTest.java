package com.epam.loganalyser.server.observability;

import com.epam.loganalyser.server.domain.LlmPurpose;
import com.epam.loganalyser.server.domain.LlmUsageByPurpose;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class UsageReportTest {

    @Test
    void addsUpTotalsAcrossPurposes() {
        UsageReport report = new UsageReport(List.of(
                new LlmUsageByPurpose(LlmPurpose.ANALYSIS, 10, 1, 6000, 2000, new BigDecimal("0.010000"), 1200),
                new LlmUsageByPurpose(LlmPurpose.EMBEDDING, 5, 0, 500, 0, new BigDecimal("0.000100"), 80)),
                List.of(), 58, 10, true);

        assertThat(report.totalCalls()).isEqualTo(15);
        assertThat(report.totalTokens()).isEqualTo(8500);
        assertThat(report.totalEstimatedCostUsd()).isEqualByComparingTo("0.0101");
    }

    @Test
    void costIsNullWhenNoCallHadOne() {
        UsageReport report = new UsageReport(List.of(
                new LlmUsageByPurpose(LlmPurpose.ANALYSIS, 1, 0, 10, 5, null, 100)), List.of(), 1, 1, false);

        assertThat(report.totalEstimatedCostUsd()).isNull();
    }

    @Test
    void callsSavedByGroupingAreOccurrencesMinusAnalyses() {
        assertThat(new UsageReport(List.of(), List.of(), 58, 8, false).callsSavedByGrouping()).isEqualTo(50);
        assertThat(new UsageReport(List.of(), List.of(), 2, 5, false).callsSavedByGrouping()).isZero();
    }
}
