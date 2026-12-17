package com.epam.loganalyser.server.ask.tools;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Builds the JSON schema of a tool's arguments object.
 */
final class ToolParameters {

    private final ObjectNode properties = JsonNodeFactory.instance.objectNode();
    private final ArrayNode required = JsonNodeFactory.instance.arrayNode();

    static ToolParameters builder() {
        return new ToolParameters();
    }

    ToolParameters string(String name, String description, boolean isRequired) {
        return property(name, "string", description, isRequired);
    }

    ToolParameters integer(String name, String description, boolean isRequired) {
        return property(name, "integer", description, isRequired);
    }

    ObjectNode build() {
        ObjectNode schema = JsonNodeFactory.instance.objectNode();
        schema.put("type", "object");
        schema.set("properties", properties);
        schema.set("required", required);
        schema.put("additionalProperties", false);
        return schema;
    }

    private ToolParameters property(String name, String type, String description, boolean isRequired) {
        ObjectNode property = properties.putObject(name);
        property.put("type", type);
        property.put("description", description);
        if (isRequired) {
            required.add(name);
        }
        return this;
    }
}
