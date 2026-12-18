package com.epam.loganalyser.server.ai;

import java.util.List;

/**
 * The model's reply to a chat call.
 *
 * @param content      the reply text; JSON when the call asked for a {@link ResponseSchema}; may be {@code null}
 *                     when the model only calls tools
 * @param model        the model that answered, as reported by the provider
 * @param usage        tokens used by the call
 * @param maskedValues how many sensitive values were masked in the request before it was sent
 * @param toolCalls    tools the model asked for; empty when it answered directly
 */
public record ChatCompletion(String content, String model, TokenUsage usage, int maskedValues,
                             List<ToolCall> toolCalls) {

    public ChatCompletion {
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }

    public ChatCompletion(String content, String model, TokenUsage usage, int maskedValues) {
        this(content, model, usage, maskedValues, List.of());
    }

    public boolean hasToolCalls() {
        return !toolCalls.isEmpty();
    }
}
