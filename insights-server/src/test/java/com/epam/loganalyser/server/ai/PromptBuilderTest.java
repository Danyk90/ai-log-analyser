package com.epam.loganalyser.server.ai;

import org.junit.jupiter.api.Test;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class PromptBuilderTest {

    private final PromptBuilder promptBuilder = new PromptBuilder();

    @Test
    void systemPromptAsksForJsonWithAllFields() {
        assertThat(promptBuilder.systemPrompt())
                .contains("JSON")
                .contains("\"summary\"", "\"rootCause\"", "\"suggestedFix\"", "\"severity\"", "\"confidence\"");
    }

    @Test
    void userPromptContainsErrorDetails() {
        String prompt = promptBuilder.userPrompt(new ErrorContext("order-service",
                "java.lang.NullPointerException", "Checkout failed", "java.lang.NullPointerException\n\tat a.B.c(B.java:1)"));

        assertThat(prompt)
                .contains("Application: order-service")
                .contains("Exception: java.lang.NullPointerException")
                .contains("Log message: Checkout failed")
                .contains("at a.B.c(B.java:1)");
    }

    @Test
    void userPromptKeepsOnlyTopOfLongStackTrace() {
        String longTrace = IntStream.rangeClosed(1, 100)
                .mapToObj(i -> "\tat frame.Number" + i + ".run(X.java:1)")
                .collect(Collectors.joining("\n"));

        String prompt = promptBuilder.userPrompt(new ErrorContext(null, "java.lang.Error", null, longTrace));

        assertThat(prompt)
                .contains("frame.Number" + PromptBuilder.MAX_STACK_TRACE_LINES + ".")
                .doesNotContain("frame.Number" + (PromptBuilder.MAX_STACK_TRACE_LINES + 1) + ".")
                .contains("Application: (none)");
    }
}
