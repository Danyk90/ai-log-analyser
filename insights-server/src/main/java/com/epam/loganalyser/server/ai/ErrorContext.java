package com.epam.loganalyser.server.ai;

import jakarta.validation.constraints.NotBlank;

/**
 * What the AI is told about an error.
 */
public record ErrorContext(
        String appName,
        @NotBlank String exceptionClass,
        String message,
        @NotBlank String stackTrace) {
}
