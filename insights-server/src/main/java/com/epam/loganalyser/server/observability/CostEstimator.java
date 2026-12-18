package com.epam.loganalyser.server.observability;

import com.epam.loganalyser.server.ai.AiProperties;
import com.epam.loganalyser.server.ai.TokenUsage;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Estimates the cost of a model call from its tokens and the configured prices.
 */
@Component
public class CostEstimator {

    private static final BigDecimal THOUSAND = BigDecimal.valueOf(1000);

    /** Matches {@code llm_call.estimated_cost_usd DECIMAL(10, 6)}. */
    static final int COST_SCALE = 6;

    private final AiProperties.Pricing pricing;

    public CostEstimator(AiProperties properties) {
        this.pricing = properties.pricing();
    }

    public boolean isConfigured() {
        return pricing.isConfigured();
    }

    /**
     * @return the cost in USD, or {@code null} if no prices are configured or the call reported no usage
     */
    public BigDecimal estimate(TokenUsage usage) {
        if (!pricing.isConfigured() || usage == null || !usage.isKnown()) {
            return null;
        }
        BigDecimal input = perThousand(usage.promptTokens(), pricing.inputPer1k());
        BigDecimal output = perThousand(usage.completionTokens(), pricing.outputPer1k());
        return input.add(output).setScale(COST_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal perThousand(Integer tokens, BigDecimal pricePer1k) {
        if (tokens == null) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(tokens).multiply(pricePer1k).divide(THOUSAND, COST_SCALE + 4, RoundingMode.HALF_UP);
    }
}
