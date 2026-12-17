package com.epam.loganalyser.server.ai;

import jakarta.validation.constraints.NotBlank;

/**
 * What the AI is told about an error. Every field except {@code fingerprint} comes from logs and is untrusted.
 *
 * @param fingerprint the error group being analysed, used only to label recorded model calls;
 *                    {@code null} for errors that are not stored, such as previews
 */
public record ErrorContext(
        String appName,
        @NotBlank String exceptionClass,
        String message,
        @NotBlank String stackTrace,
        String fingerprint) {

    /** An error that does not belong to a stored group. */
    public ErrorContext(String appName, String exceptionClass, String message, String stackTrace) {
        this(appName, exceptionClass, message, stackTrace, null);
    }
}
