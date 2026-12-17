package com.epam.loganalyser.server.ai.dial;

import com.epam.loganalyser.server.ai.ResponseSchema;
import com.epam.loganalyser.server.domain.Severity;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.Arrays;

/**
 * JSON schema of the insight reply, sent as structured output. It matches the keys the system prompt describes
 * and is strict-mode compatible: every property is required and no other properties are allowed. Ranges such as
 * confidence 0 to 1 are not expressible in strict mode, so they are enforced in code.
 */
public final class InsightSchema {

    public static final String NAME = "error_insight";

    private static final ResponseSchema DEFINITION = new ResponseSchema(NAME, build());

    private InsightSchema() {
    }

    public static ResponseSchema definition() {
        return DEFINITION;
    }

    private static ObjectNode build() {
        JsonNodeFactory json = JsonNodeFactory.instance;
        ObjectNode properties = json.objectNode();
        properties.set("summary", text("One sentence saying what went wrong, in plain English."));
        properties.set("rootCause", text("The most likely cause, naming the class and method involved."));
        properties.set("suggestedFix", text("A concrete change the developer can make."));
        ObjectNode severity = text("Severity judged by user impact.");
        ArrayNode severities = severity.putArray("enum");
        Arrays.stream(Severity.values()).forEach(value -> severities.add(value.name()));
        properties.set("severity", severity);
        ObjectNode confidence = json.objectNode();
        confidence.put("type", "number");
        confidence.put("description", "How sure the model is of the root cause, from 0 to 1.");
        properties.set("confidence", confidence);

        ObjectNode schema = json.objectNode();
        schema.put("type", "object");
        schema.set("properties", properties);
        ArrayNode required = schema.putArray("required");
        properties.fieldNames().forEachRemaining(required::add);
        schema.put("additionalProperties", false);
        return schema;
    }

    private static ObjectNode text(String description) {
        ObjectNode node = JsonNodeFactory.instance.objectNode();
        node.put("type", "string");
        node.put("description", description);
        return node;
    }
}
