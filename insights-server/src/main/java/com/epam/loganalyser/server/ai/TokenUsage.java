package com.epam.loganalyser.server.ai;

/**
 * Tokens a model call used, as reported by the provider. Either count is {@code null} if it was not reported.
 */
public record TokenUsage(Integer promptTokens, Integer completionTokens) {

    /** For calls that returned no usage, such as failed calls. */
    public static final TokenUsage UNKNOWN = new TokenUsage(null, null);

    public boolean isKnown() {
        return promptTokens != null || completionTokens != null;
    }
}
