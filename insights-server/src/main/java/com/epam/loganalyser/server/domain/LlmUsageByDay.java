package com.epam.loganalyser.server.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Model usage totals for one day (UTC). {@code estimatedCostUsd} is {@code null} when no call had a cost.
 */
public record LlmUsageByDay(
        LocalDate day,
        long calls,
        long promptTokens,
        long completionTokens,
        BigDecimal estimatedCostUsd) {

    public long totalTokens() {
        return promptTokens + completionTokens;
    }
}
