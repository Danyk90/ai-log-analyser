package com.epam.loganalyser.server.ai;

import org.springframework.stereotype.Component;

import java.util.stream.Collectors;

/**
 * Builds the chat prompt that asks the model for a JSON explanation of an error.
 */
@Component
public class PromptBuilder {

    /** Enough frames to show the cause; the rest of a long trace only costs tokens. */
    static final int MAX_STACK_TRACE_LINES = 40;

    private static final String SYSTEM_PROMPT = """
            You are a senior Java engineer helping a developer triage a production error.
            Explain the error from the exception and stack trace you are given.
            Reply with a single JSON object and nothing else, using exactly these keys:
              "summary": one sentence saying what went wrong, in plain English,
              "rootCause": the most likely cause, naming the class and method involved,
              "suggestedFix": a concrete change the developer can make,
              "severity": one of "LOW", "MEDIUM", "HIGH", "CRITICAL", judged by user impact,
              "confidence": a number from 0 to 1 for how sure you are of the root cause.
            Do not invent code you cannot see; say what to check instead.
            """;

    public String systemPrompt() {
        return SYSTEM_PROMPT;
    }

    public String userPrompt(ErrorContext error) {
        return """
                Application: %s
                Exception: %s
                Log message: %s
                Stack trace:
                %s
                """.formatted(
                orUnknown(error.appName()),
                error.exceptionClass(),
                orUnknown(error.message()),
                topLines(error.stackTrace()));
    }

    private static String topLines(String stackTrace) {
        return stackTrace.lines().limit(MAX_STACK_TRACE_LINES).collect(Collectors.joining("\n"));
    }

    private static String orUnknown(String value) {
        return value == null || value.isBlank() ? "(none)" : value;
    }
}
