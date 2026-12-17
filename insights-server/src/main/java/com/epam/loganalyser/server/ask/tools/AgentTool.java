package com.epam.loganalyser.server.ask.tools;

import com.epam.loganalyser.server.ai.ToolDefinition;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * A read-only tool the Ask agent can call. Implementations must not change data and should return expected
 * problems (bad arguments, not found, rejected SQL) as {@link ToolResult#failure}, not as exceptions.
 */
public interface AgentTool {

    ToolDefinition definition();

    ToolResult execute(JsonNode arguments);

    default String name() {
        return definition().name();
    }

    /** How the call's input appears in the trace; the SQL tool shows the query itself. */
    default String describeInput(JsonNode arguments) {
        return arguments.toString();
    }
}
