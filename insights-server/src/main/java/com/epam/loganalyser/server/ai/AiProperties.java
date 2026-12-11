package com.epam.loganalyser.server.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI settings. {@code provider} picks the client: {@code stub} (default, no network) or {@code dial}.
 */
@ConfigurationProperties(prefix = "insight.ai")
public record AiProperties(String provider, Dial dial) {

    public AiProperties {
        if (provider == null || provider.isBlank()) {
            provider = "stub";
        }
        if (dial == null) {
            dial = new Dial(null, null, null, null);
        }
    }

    /**
     * EPAM DIAL connection, Azure OpenAI style.
     */
    public record Dial(String url, String apiKey, String model, String apiVersion) {
    }
}
