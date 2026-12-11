package com.epam.loganalyser.lib;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import org.slf4j.LoggerFactory;

final class TestEvents {

    // The context bound through SLF4J has an MDC adapter; a bare new LoggerContext() does not
    private static final LoggerContext CONTEXT = (LoggerContext) LoggerFactory.getILoggerFactory();

    private TestEvents() {
    }

    static LoggingEvent event(Level level, String message, Throwable throwable) {
        Logger logger = CONTEXT.getLogger("com.shop.order.service.CheckoutService");
        return new LoggingEvent(Logger.class.getName(), logger, level, message, throwable, null);
    }
}
