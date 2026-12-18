package com.epam.loganalyser.server.observability;

import com.epam.loganalyser.server.ai.TokenUsage;
import com.epam.loganalyser.server.domain.LlmPurpose;

import java.util.Objects;

/**
 * What is known about one finished model call.
 *
 * @param fingerprint   the error group the call was about, or {@code null}
 * @param model         the model that answered, or the configured model if the call failed before a reply
 * @param promptVersion the prompt version, or {@code null} for calls without a versioned prompt
 * @param success       {@code true} if the call returned a complete, usable reply
 */
public record LlmCallMetrics(
        LlmPurpose purpose,
        String fingerprint,
        String model,
        String promptVersion,
        TokenUsage usage,
        long latencyMs,
        boolean success) {

    public LlmCallMetrics {
        Objects.requireNonNull(purpose, "purpose");
        if (usage == null) {
            usage = TokenUsage.UNKNOWN;
        }
    }
}
