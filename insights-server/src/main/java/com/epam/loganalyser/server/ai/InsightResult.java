package com.epam.loganalyser.server.ai;

import com.epam.loganalyser.server.domain.Severity;

import java.math.BigDecimal;

/**
 * The AI explanation of an error.
 */
public record InsightResult(
        String summary,
        String rootCause,
        String suggestedFix,
        Severity severity,
        BigDecimal confidence,
        String model) {
}
