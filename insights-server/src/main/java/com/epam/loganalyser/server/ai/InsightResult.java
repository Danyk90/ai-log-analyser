package com.epam.loganalyser.server.ai;

import com.epam.loganalyser.server.domain.Severity;

import java.math.BigDecimal;

/**
 * The AI explanation of an error.
 *
 * @param maskedValues how many sensitive values were masked in the prompt before it was sent to the AI
 */
public record InsightResult(
        String summary,
        String rootCause,
        String suggestedFix,
        Severity severity,
        BigDecimal confidence,
        String model,
        int maskedValues) {
}
