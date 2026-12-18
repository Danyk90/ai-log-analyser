package com.epam.loganalyser.server.ask.tools;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.sql.Timestamp;
import java.time.temporal.TemporalAccessor;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Turns tool output into compact JSON for the model, with bounded size: every token of a tool result is paid
 * for on each following step of the conversation.
 */
final class ToolJson {

    /** Long values such as stack traces are cut to this many characters. */
    static final int MAX_VALUE_LENGTH = 1000;

    /** Whole tool results are cut to this many characters. */
    static final int MAX_RESULT_LENGTH = 12_000;

    private final ObjectMapper objectMapper;

    ToolJson(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    String write(Object value) {
        try {
            String json = objectMapper.writeValueAsString(value);
            if (json.length() <= MAX_RESULT_LENGTH) {
                return json;
            }
            return json.substring(0, MAX_RESULT_LENGTH) + "... [result cut at " + MAX_RESULT_LENGTH
                    + " characters; ask for fewer rows or columns]";
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialise tool result", e);
        }
    }

    /** JDBC and JPA values as JSON-friendly values: times as ISO strings, long text shortened. */
    static Object value(Object value) {
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime().toString();
        }
        if (value instanceof TemporalAccessor || value instanceof Enum<?>) {
            return value.toString();
        }
        if (value instanceof String text && text.length() > MAX_VALUE_LENGTH) {
            return text.substring(0, MAX_VALUE_LENGTH) + "...";
        }
        return value;
    }

    static Map<String, Object> row(Map<String, Object> row) {
        Map<String, Object> converted = new LinkedHashMap<>();
        row.forEach((column, value) -> converted.put(column, value(value)));
        return converted;
    }

    /** A required string argument, or {@code null} if it is missing or blank. */
    static String text(JsonNode arguments, String name) {
        JsonNode node = arguments.get(name);
        if (node == null || node.isNull() || !node.isTextual() || node.asText().isBlank()) {
            return null;
        }
        return node.asText().strip();
    }
}
