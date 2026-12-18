package com.epam.loganalyser.server.observability;

import com.epam.loganalyser.server.ai.AiProperties;
import com.epam.loganalyser.server.ai.TokenUsage;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CostEstimatorTest {

    @Test
    void multipliesTokensByPricePerThousand() {
        CostEstimator estimator = estimator("0.0025", "0.01");

        // 1,200 * 0.0025 / 1000 + 300 * 0.01 / 1000 = 0.003 + 0.003
        assertThat(estimator.estimate(new TokenUsage(1200, 300))).isEqualByComparingTo("0.006");
        assertThat(estimator.estimate(new TokenUsage(1200, 300)).scale()).isEqualTo(CostEstimator.COST_SCALE);
    }

    @Test
    void roundsToSixDecimals() {
        CostEstimator estimator = estimator("0.0025", "0");

        assertThat(estimator.estimate(new TokenUsage(1, 0))).isEqualTo(new BigDecimal("0.000003"));
    }

    @Test
    void treatsAMissingCountAsZero() {
        CostEstimator estimator = estimator("0.001", "0.002");

        assertThat(estimator.estimate(new TokenUsage(1000, null))).isEqualByComparingTo("0.001");
    }

    @Test
    void returnsNullWithoutPrices() {
        CostEstimator estimator = estimator(null, null);

        assertThat(estimator.isConfigured()).isFalse();
        assertThat(estimator.estimate(new TokenUsage(1000, 100))).isNull();
    }

    @Test
    void returnsNullWithoutUsage() {
        CostEstimator estimator = estimator("0.001", "0.002");

        assertThat(estimator.isConfigured()).isTrue();
        assertThat(estimator.estimate(TokenUsage.UNKNOWN)).isNull();
        assertThat(estimator.estimate(null)).isNull();
    }

    @Test
    void rejectsNegativePrices() {
        assertThatThrownBy(() -> estimator("-0.01", "0")).isInstanceOf(IllegalArgumentException.class);
    }

    private static CostEstimator estimator(String input, String output) {
        return new CostEstimator(new AiProperties("dial", null, new AiProperties.Pricing(
                input == null ? null : new BigDecimal(input), output == null ? null : new BigDecimal(output))));
    }
}
