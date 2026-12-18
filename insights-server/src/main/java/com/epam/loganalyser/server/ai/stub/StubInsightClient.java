package com.epam.loganalyser.server.ai.stub;

import com.epam.loganalyser.server.ai.ErrorContext;
import com.epam.loganalyser.server.ai.InsightClient;
import com.epam.loganalyser.server.ai.InsightResult;
import com.epam.loganalyser.server.ai.PromptBuilder;
import com.epam.loganalyser.server.domain.Severity;
import com.epam.loganalyser.server.guard.masking.SensitiveDataMasker;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Offline stand-in for DIAL: returns a canned explanation so the app runs without an API key. It still reports how
 * many values would have been masked in the prompt, so the guardrails can be shown offline.
 */
@Component
@ConditionalOnProperty(name = "insight.ai.provider", havingValue = "stub", matchIfMissing = true)
public class StubInsightClient implements InsightClient {

    public static final String MODEL = "stub";

    private final PromptBuilder promptBuilder;
    private final SensitiveDataMasker masker;

    public StubInsightClient(PromptBuilder promptBuilder, SensitiveDataMasker masker) {
        this.promptBuilder = promptBuilder;
        this.masker = masker;
    }

    @Override
    public InsightResult explain(ErrorContext error) {
        String exception = simpleName(error.exceptionClass());
        return new InsightResult(
                exception + " in " + (error.appName() == null ? "the application" : error.appName()) + ".",
                "Stub analysis: no AI model was called. Set insight.ai.provider=dial to get a real root cause.",
                "Check the top frame of the stack trace for the failing call.",
                Severity.MEDIUM,
                new BigDecimal("0.10"),
                MODEL,
                masker.mask(promptBuilder.userPrompt(error)).replacements());
    }

    private static String simpleName(String className) {
        return className.substring(className.lastIndexOf('.') + 1);
    }
}
