package com.epam.loganalyser.server.guard.masking;

/**
 * Text with sensitive values replaced by placeholders.
 *
 * @param text         the masked text
 * @param replacements how many values were replaced
 */
public record MaskedText(String text, int replacements) {
}
