package com.epam.loganalyser.lib;

import java.time.Instant;

/**
 * A captured error as sent to the insights server.
 */
public record ErrorEventPayload(
        String appName,
        String component,
        Instant occurredAt,
        String level,
        String message,
        String exceptionClass,
        String stackTrace,
        String correlationId,
        String userId) {
}
