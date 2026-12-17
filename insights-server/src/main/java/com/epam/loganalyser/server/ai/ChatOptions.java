package com.epam.loganalyser.server.ai;

import com.epam.loganalyser.server.domain.LlmPurpose;

import java.util.Objects;

/**
 * Per-call settings for a chat completion, plus the labels recorded with the call for observability.
 *
 * @param purpose        what the call is for; recorded with its usage
 * @param fingerprint    the error group the call is about, or {@code null}
 * @param promptVersion  version of the prompt used, so results can be compared between prompt changes
 * @param responseSchema the schema the reply must follow, or {@code null} for free text
 */
public record ChatOptions(LlmPurpose purpose, String fingerprint, String promptVersion, ResponseSchema responseSchema) {

    public ChatOptions {
        Objects.requireNonNull(purpose, "purpose");
    }
}
