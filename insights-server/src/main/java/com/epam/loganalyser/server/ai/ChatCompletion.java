package com.epam.loganalyser.server.ai;

/**
 * The model's reply to a chat call.
 *
 * @param content      the reply text; JSON when the call asked for a {@link ResponseSchema}
 * @param model        the model that answered, as reported by the provider
 * @param usage        tokens used by the call
 * @param maskedValues how many sensitive values were masked in the request before it was sent
 */
public record ChatCompletion(String content, String model, TokenUsage usage, int maskedValues) {
}
