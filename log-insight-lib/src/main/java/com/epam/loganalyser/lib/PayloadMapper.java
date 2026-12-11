package com.epam.loganalyser.lib;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;

import java.time.Instant;
import java.util.Map;

/**
 * Maps a Logback event that carries an exception to an {@link ErrorEventPayload}.
 */
public class PayloadMapper {

    static final String MDC_CORRELATION_ID = "correlationId";
    static final String MDC_USER_ID = "userId";

    public ErrorEventPayload map(ILoggingEvent event, String appName) {
        IThrowableProxy throwable = event.getThrowableProxy();
        Map<String, String> mdc = event.getMDCPropertyMap();
        return new ErrorEventPayload(
                appName,
                simpleName(event.getLoggerName()),
                Instant.ofEpochMilli(event.getTimeStamp()),
                event.getLevel().toString(),
                event.getFormattedMessage(),
                throwable.getClassName(),
                ThrowableProxyUtil.asString(throwable),
                mdc.get(MDC_CORRELATION_ID),
                mdc.get(MDC_USER_ID));
    }

    private static String simpleName(String loggerName) {
        if (loggerName == null) {
            return null;
        }
        int lastDot = loggerName.lastIndexOf('.');
        return lastDot < 0 ? loggerName : loggerName.substring(lastDot + 1);
    }
}
