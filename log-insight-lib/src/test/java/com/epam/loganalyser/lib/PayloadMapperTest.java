package com.epam.loganalyser.lib;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.LoggingEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static com.epam.loganalyser.lib.TestEvents.event;
import static org.assertj.core.api.Assertions.assertThat;

class PayloadMapperTest {

    private final PayloadMapper mapper = new PayloadMapper();

    @Test
    void mapsAllFields() {
        LoggingEvent event = event(Level.ERROR, "Checkout failed", new NullPointerException("cart is null"));
        event.setTimeStamp(1_765_000_000_000L);
        event.setMDCPropertyMap(Map.of(
                PayloadMapper.MDC_CORRELATION_ID, "c0ffee00-0000-0000-0000-000000000001",
                PayloadMapper.MDC_USER_ID, "jdoe"));

        ErrorEventPayload payload = mapper.map(event, "order-service");

        assertThat(payload.appName()).isEqualTo("order-service");
        assertThat(payload.component()).isEqualTo("CheckoutService");
        assertThat(payload.occurredAt()).isEqualTo(Instant.ofEpochMilli(1_765_000_000_000L));
        assertThat(payload.level()).isEqualTo("ERROR");
        assertThat(payload.message()).isEqualTo("Checkout failed");
        assertThat(payload.exceptionClass()).isEqualTo("java.lang.NullPointerException");
        assertThat(payload.stackTrace())
                .startsWith("java.lang.NullPointerException: cart is null")
                .contains("at com.epam.loganalyser.lib.PayloadMapperTest.mapsAllFields");
        assertThat(payload.correlationId()).isEqualTo("c0ffee00-0000-0000-0000-000000000001");
        assertThat(payload.userId()).isEqualTo("jdoe");
    }

    @Test
    void leavesMdcFieldsEmptyWhenAbsent() {
        ErrorEventPayload payload = mapper.map(event(Level.ERROR, "Failed", new RuntimeException()), "app");

        assertThat(payload.correlationId()).isNull();
        assertThat(payload.userId()).isNull();
    }
}
