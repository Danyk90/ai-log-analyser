package com.epam.loganalyser.server.domain;

import java.math.BigDecimal;

/**
 * Model usage totals for one {@link LlmPurpose}. {@code estimatedCostUsd} is {@code null} when no call had a cost.
 */
public record LlmUsageByPurpose(
        LlmPurpose purpose,
        long calls,
        long failedCalls,
        long promptTokens,
        long completionTokens,
        BigDecimal estimatedCostUsd,
        double averageLatencyMs) {

    public long totalTokens() {
        return promptTokens + completionTokens;
    }
}
