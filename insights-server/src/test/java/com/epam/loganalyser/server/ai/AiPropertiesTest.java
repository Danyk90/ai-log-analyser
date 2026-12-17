package com.epam.loganalyser.server.ai;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiPropertiesTest {

    @Test
    void defaultsToStubWithBoundedRepliesAndJsonSchema() {
        AiProperties properties = new AiProperties(null, null, null);

        assertThat(properties.provider()).isEqualTo("stub");
        assertThat(properties.dial().maxTokens()).isEqualTo(AiProperties.Dial.DEFAULT_MAX_TOKENS);
        assertThat(properties.dial().responseFormat()).isEqualTo(AiProperties.ResponseFormat.JSON_SCHEMA);
        assertThat(properties.dial().temperature()).isNull();
        assertThat(properties.pricing().isConfigured()).isFalse();
    }

    @Test
    void pricingIsConfiguredWhenEitherPriceIsSet() {
        assertThat(new AiProperties.Pricing(BigDecimal.ZERO, new BigDecimal("0.01")).isConfigured()).isTrue();
    }

    @Test
    void rejectsOutOfRangeSettings() {
        assertThatThrownBy(() -> new AiProperties.Dial(null, null, null, null, 3.0, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("temperature");
        assertThatThrownBy(() -> new AiProperties.Dial(null, null, null, null, null, 0, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("max-tokens");
    }
}
