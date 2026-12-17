package com.epam.loganalyser.server.ai;

import java.util.Objects;

/**
 * A tool call the model asked for.
 *
 * @param id        provider-assigned id; the tool result must refer to it
 * @param name      the tool to run
 * @param arguments the arguments as a JSON object string, exactly as the model produced them
 */
public record ToolCall(String id, String name, String arguments) {

    public ToolCall {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        if (arguments == null || arguments.isBlank()) {
            arguments = "{}";
        }
    }
}
