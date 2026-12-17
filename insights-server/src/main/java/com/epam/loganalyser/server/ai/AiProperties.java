package com.epam.loganalyser.server.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

/**
 * AI settings. {@code provider} picks the client: {@code stub} (default, no network) or {@code dial}.
 */
@ConfigurationProperties(prefix = "insight.ai")
public record AiProperties(String provider, Dial dial, Pricing pricing) {

    public AiProperties {
        if (provider == null || provider.isBlank()) {
            provider = "stub";
        }
        if (dial == null) {
            dial = new Dial(null, null, null, null, null, null, null);
        }
        if (pricing == null) {
            pricing = new Pricing(null, null);
        }
    }

    /**
     * EPAM DIAL connection, OpenAI style.
     *
     * @param temperature    sampling temperature; {@code null} leaves it to the model (some models reject it)
     * @param maxTokens      upper bound on reply tokens, which also bounds the cost of a call
     * @param responseFormat how the reply format is enforced; see {@link ResponseFormat}
     */
    public record Dial(String url, String apiKey, String model, String apiVersion, Double temperature,
                       Integer maxTokens, ResponseFormat responseFormat) {

        public static final int DEFAULT_MAX_TOKENS = 800;

        public Dial {
            if (maxTokens == null) {
                maxTokens = DEFAULT_MAX_TOKENS;
            }
            if (maxTokens <= 0) {
                throw new IllegalArgumentException("insight.ai.dial.max-tokens must be positive");
            }
            if (temperature != null && (temperature < 0 || temperature > 2)) {
                throw new IllegalArgumentException("insight.ai.dial.temperature must be between 0 and 2");
            }
            if (responseFormat == null) {
                responseFormat = ResponseFormat.JSON_SCHEMA;
            }
        }
    }

    /**
     * How structured replies are requested from the model. The reply is validated in code in every mode.
     */
    public enum ResponseFormat {
        /** {@code response_format} of type {@code json_schema} with {@code strict: true}. */
        JSON_SCHEMA,
        /** {@code response_format} of type {@code json_object}, for deployments without JSON schema support. */
        JSON_OBJECT,
        /** No {@code response_format}; the prompt alone asks for JSON. */
        NONE
    }

    /**
     * Model prices in USD per 1,000 tokens, used only for cost estimates. Zero or unset means "not configured".
     */
    public record Pricing(BigDecimal inputPer1k, BigDecimal outputPer1k) {

        public Pricing {
            if (inputPer1k == null) {
                inputPer1k = BigDecimal.ZERO;
            }
            if (outputPer1k == null) {
                outputPer1k = BigDecimal.ZERO;
            }
            if (inputPer1k.signum() < 0 || outputPer1k.signum() < 0) {
                throw new IllegalArgumentException("insight.ai.pricing values must not be negative");
            }
        }

        public boolean isConfigured() {
            return inputPer1k.signum() > 0 || outputPer1k.signum() > 0;
        }
    }
}
