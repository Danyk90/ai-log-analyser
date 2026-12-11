package com.epam.loganalyser.server.ingest;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

/**
 * A captured error as sent by log-insight-lib.
 */
public record ErrorEventRequest(
        @NotBlank String appName,
        String component,
        Instant occurredAt,
        String level,
        String message,
        @NotBlank String exceptionClass,
        @NotBlank String stackTrace,
        String correlationId,
        String userId) {
}
