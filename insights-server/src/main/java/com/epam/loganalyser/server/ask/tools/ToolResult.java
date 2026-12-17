package com.epam.loganalyser.server.ask.tools;

import java.util.Objects;

/**
 * What a tool returns.
 *
 * @param content sent back to the model; for a failure, a message it can act on
 * @param summary one line for the trace on the Ask page, such as "12 rows"
 * @param success {@code false} for rejected or failed calls
 */
public record ToolResult(String content, String summary, boolean success) {

    public ToolResult {
        Objects.requireNonNull(content, "content");
        Objects.requireNonNull(summary, "summary");
    }

    public static ToolResult success(String content, String summary) {
        return new ToolResult(content, summary, true);
    }

    /** The model sees the message as a tool error, so it can correct its call. */
    public static ToolResult failure(String message) {
        return new ToolResult("ERROR: " + message, message, false);
    }
}
