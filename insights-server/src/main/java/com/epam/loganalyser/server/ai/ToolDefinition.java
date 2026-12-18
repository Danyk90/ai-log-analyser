package com.epam.loganalyser.server.ai;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Objects;

/**
 * A tool the model may call.
 *
 * @param name        letters, digits, underscores and dashes only
 * @param description tells the model when to use the tool
 * @param parameters  JSON schema of the arguments object
 */
public record ToolDefinition(String name, String description, JsonNode parameters) {

    public ToolDefinition {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(parameters, "parameters");
        if (!name.matches("[A-Za-z0-9_-]{1,64}")) {
            throw new IllegalArgumentException("Invalid tool name: " + name);
        }
    }
}
