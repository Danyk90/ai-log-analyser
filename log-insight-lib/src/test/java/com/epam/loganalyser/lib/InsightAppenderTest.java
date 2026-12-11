package com.epam.loganalyser.lib;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static com.epam.loganalyser.lib.TestEvents.event;
import static org.assertj.core.api.Assertions.assertThat;

class InsightAppenderTest {

    private final List<ErrorEventPayload> sent = new CopyOnWriteArrayList<>();
    private InsightAppender appender;

    @BeforeEach
    void setUp() {
        appender = new InsightAppender();
        appender.setContext(new LoggerContext());
        appender.setAppName("order-service");
        appender.setSender(sent::add);
        appender.start();
    }

    @Test
    void sendsErrorWithException() {
        appender.doAppend(event(Level.ERROR, "Checkout failed", new NullPointerException("cart is null")));
        appender.stop();

        assertThat(sent).singleElement().satisfies(payload -> {
            assertThat(payload.appName()).isEqualTo("order-service");
            assertThat(payload.exceptionClass()).isEqualTo("java.lang.NullPointerException");
        });
    }

    @Test
    void ignoresErrorWithoutException() {
        appender.doAppend(event(Level.ERROR, "Something went wrong", null));
        appender.stop();

        assertThat(sent).isEmpty();
    }

    @Test
    void ignoresLevelsBelowError() {
        appender.doAppend(event(Level.WARN, "Retrying", new IllegalStateException()));
        appender.doAppend(event(Level.INFO, "Order placed", null));
        appender.stop();

        assertThat(sent).isEmpty();
    }

    @Test
    void ignoresEventsLoggedBySenderThread() {
        LoggingEvent event = event(Level.ERROR, "Send failed", new RuntimeException());
        event.setThreadName(InsightAppender.SENDER_THREAD_NAME);

        assertThat(InsightAppender.isCapturable(event)).isFalse();
    }

    @Test
    void failingSenderDoesNotThrowToCaller() {
        InsightAppender failing = new InsightAppender();
        failing.setContext(new LoggerContext());
        failing.setSender(payload -> {
            throw new IllegalStateException("server down");
        });
        failing.start();

        failing.doAppend(event(Level.ERROR, "Checkout failed", new RuntimeException()));
        failing.stop();

        assertThat(failing.getStatusManager().getCopyOfStatusList())
                .anySatisfy(status -> assertThat(status.getMessage()).contains("server down"));
    }

    @Test
    void doesNotStartWithoutServerUrl() {
        InsightAppender unconfigured = new InsightAppender();
        unconfigured.setContext(new LoggerContext());
        unconfigured.start();

        assertThat(unconfigured.isStarted()).isFalse();
    }
}
