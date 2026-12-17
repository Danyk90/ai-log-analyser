package com.epam.loganalyser.server.ai;

import java.util.List;
import java.util.Objects;

/**
 * One message in a chat with a model.
 *
 * @param content    the text; may be {@code null} only for an assistant message that calls tools
 * @param toolCalls  tools an assistant message asked for; empty for other roles
 * @param toolCallId for a {@link Role#TOOL} message, the id of the call it answers
 */
public record ChatMessage(Role role, String content, List<ToolCall> toolCalls, String toolCallId) {

    public enum Role {
        SYSTEM,
        USER,
        ASSISTANT,
        TOOL
    }

    public ChatMessage {
        Objects.requireNonNull(role, "role");
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
        if (content == null && !(role == Role.ASSISTANT && !toolCalls.isEmpty())) {
            throw new IllegalArgumentException("content is required for a " + role + " message without tool calls");
        }
        if (!toolCalls.isEmpty() && role != Role.ASSISTANT) {
            throw new IllegalArgumentException("Only assistant messages can call tools");
        }
        if ((role == Role.TOOL) != (toolCallId != null)) {
            throw new IllegalArgumentException("toolCallId is required for tool messages and only for them");
        }
    }

    public ChatMessage(Role role, String content) {
        this(role, content, List.of(), null);
    }

    public static ChatMessage system(String content) {
        return new ChatMessage(Role.SYSTEM, content);
    }

    public static ChatMessage user(String content) {
        return new ChatMessage(Role.USER, content);
    }

    /** The model's turn, as returned in a {@link ChatCompletion}, to send back in the next call. */
    public static ChatMessage assistant(String content, List<ToolCall> toolCalls) {
        return new ChatMessage(Role.ASSISTANT, content, toolCalls, null);
    }

    public static ChatMessage toolResult(String toolCallId, String content) {
        return new ChatMessage(Role.TOOL, content, List.of(), toolCallId);
    }
}
