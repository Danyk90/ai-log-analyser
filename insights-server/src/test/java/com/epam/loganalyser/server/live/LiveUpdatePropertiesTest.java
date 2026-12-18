package com.epam.loganalyser.server.live;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LiveUpdatePropertiesTest {

    @Test
    void defaultsAreAppliedWhenNothingIsConfigured() {
        LiveUpdateProperties properties = new LiveUpdateProperties(null, null, null, null);

        assertThat(properties.maxSubscribers()).isEqualTo(100);
        assertThat(properties.streamTimeout()).isEqualTo(Duration.ofMinutes(30));
        assertThat(properties.heartbeatInterval()).isEqualTo(Duration.ofSeconds(20));
        assertThat(properties.reconnectDelay()).isEqualTo(Duration.ofSeconds(3));
    }

    @Test
    void explicitValuesAreKept() {
        LiveUpdateProperties properties = new LiveUpdateProperties(5, Duration.ofMinutes(1),
                Duration.ofSeconds(7), Duration.ofMillis(500));

        assertThat(properties.maxSubscribers()).isEqualTo(5);
        assertThat(properties.streamTimeout()).isEqualTo(Duration.ofMinutes(1));
        assertThat(properties.heartbeatInterval()).isEqualTo(Duration.ofSeconds(7));
        assertThat(properties.reconnectDelay()).isEqualTo(Duration.ofMillis(500));
    }

    @Test
    void maxSubscribersBelowOneIsRejected() {
        assertThatThrownBy(() -> new LiveUpdateProperties(0, null, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("max-subscribers");
        assertThatThrownBy(() -> new LiveUpdateProperties(-3, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aSingleSubscriberIsAllowed() {
        assertThat(new LiveUpdateProperties(1, null, null, null).maxSubscribers()).isEqualTo(1);
    }
}
