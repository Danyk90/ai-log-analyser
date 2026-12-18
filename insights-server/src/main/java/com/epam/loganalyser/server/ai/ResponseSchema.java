package com.epam.loganalyser.server.ai;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Objects;

/**
 * A JSON schema the model's reply must follow (structured output).
 *
 * @param name   short identifier sent to the provider, letters, digits, underscores and dashes only
 * @param schema the JSON schema of the reply object
 */
public record ResponseSchema(String name, JsonNode schema) {

    public ResponseSchema {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(schema, "schema");
        if (!name.matches("[A-Za-z0-9_-]{1,64}")) {
            throw new IllegalArgumentException("Invalid response schema name: " + name);
        }
    }
}
