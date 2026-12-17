package com.epam.loganalyser.server.observability;

import com.epam.loganalyser.server.domain.LlmUsageByDay;
import com.epam.loganalyser.server.domain.LlmUsageByPurpose;

import java.math.BigDecimal;
import java.util.List;

/**
 * Model usage and cost for the usage page.
 *
 * @param byPurpose              all-time totals per purpose
 * @param byDay                  totals per day for the last {@link UsageReportService#DAYS} days, newest first
 * @param errorOccurrences       error events received, which is how many analyses would run without grouping
 * @param analysisCalls          analysis calls actually made
 * @param costConfigured         {@code false} when no prices are set, so the page shows tokens only
 */
public record UsageReport(
        List<LlmUsageByPurpose> byPurpose,
        List<LlmUsageByDay> byDay,
        long errorOccurrences,
        long analysisCalls,
        boolean costConfigured) {

    public UsageReport {
        byPurpose = List.copyOf(byPurpose);
        byDay = List.copyOf(byDay);
    }

    /** AI calls avoided because repeated errors share one analysis. Never negative. */
    public long callsSavedByGrouping() {
        return Math.max(0, errorOccurrences - analysisCalls);
    }

    public long totalCalls() {
        return byPurpose.stream().mapToLong(LlmUsageByPurpose::calls).sum();
    }

    public long totalTokens() {
        return byPurpose.stream().mapToLong(LlmUsageByPurpose::totalTokens).sum();
    }

    /** {@code null} when no call had a cost. */
    public BigDecimal totalEstimatedCostUsd() {
        return byPurpose.stream()
                .map(LlmUsageByPurpose::estimatedCostUsd)
                .filter(cost -> cost != null)
                .reduce(BigDecimal::add)
                .orElse(null);
    }
}
