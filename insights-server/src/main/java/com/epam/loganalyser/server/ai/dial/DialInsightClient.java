package com.epam.loganalyser.server.ai.dial;

import com.epam.loganalyser.server.ai.ChatClient;
import com.epam.loganalyser.server.ai.ChatCompletion;
import com.epam.loganalyser.server.ai.ChatMessage;
import com.epam.loganalyser.server.ai.ChatOptions;
import com.epam.loganalyser.server.ai.ErrorContext;
import com.epam.loganalyser.server.ai.InsightClient;
import com.epam.loganalyser.server.ai.InsightException;
import com.epam.loganalyser.server.ai.InsightResult;
import com.epam.loganalyser.server.ai.PromptBuilder;
import com.epam.loganalyser.server.domain.LlmPurpose;
import com.epam.loganalyser.server.domain.Severity;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Explains errors with an LLM through EPAM DIAL, asking for a reply that follows {@link InsightSchema}.
 *
 * <p>The schema is a contract with the model, not a guarantee, so the reply is still validated here: a reply that
 * cannot be used fails with {@link InsightException} and the group ends as {@code ANALYSIS_FAILED}.
 */
@Component
@ConditionalOnProperty(name = "insight.ai.provider", havingValue = "dial")
public class DialInsightClient implements InsightClient {

    private static final Pattern CODE_FENCE = Pattern.compile("```(?:json)?\\s*(.*?)\\s*```", Pattern.DOTALL);

    private final ChatClient chatClient;
    private final PromptBuilder promptBuilder;
    private final ObjectMapper objectMapper;

    public DialInsightClient(ChatClient chatClient, PromptBuilder promptBuilder, ObjectMapper objectMapper) {
        this.chatClient = chatClient;
        this.promptBuilder = promptBuilder;
        this.objectMapper = objectMapper;
    }

    @Override
    public InsightResult explain(ErrorContext error) {
        ChatCompletion completion = chatClient.complete(
                List.of(ChatMessage.system(promptBuilder.systemPrompt()),
                        ChatMessage.user(promptBuilder.userPrompt(error))),
                new ChatOptions(LlmPurpose.ANALYSIS, error.fingerprint(), PromptBuilder.PROMPT_VERSION,
                        InsightSchema.definition()));
        return toResult(completion);
    }

    private InsightResult toResult(ChatCompletion completion) {
        ModelInsight insight = parse(completion.content());
        if (isBlank(insight.summary()) || isBlank(insight.rootCause()) || isBlank(insight.suggestedFix())) {
            throw new InsightException("DIAL reply is missing summary, rootCause or suggestedFix");
        }
        return new InsightResult(
                insight.summary().strip(),
                insight.rootCause().strip(),
                insight.suggestedFix().strip(),
                toSeverity(insight.severity()),
                toConfidence(insight.confidence()),
                completion.model(),
                completion.maskedValues());
    }

    private ModelInsight parse(String content) {
        if (isBlank(content)) {
            throw new InsightException("DIAL reply is empty");
        }
        // Without structured output, models sometimes wrap JSON in a markdown code fence despite being told not to.
        // A reply that is already a JSON object is used as it is: its fields can contain code fences themselves,
        // such as a suggestedFix with a code sample, and those must not be mistaken for the wrapper.
        String json = content.strip();
        if (!json.startsWith("{")) {
            Matcher fenced = CODE_FENCE.matcher(json);
            if (fenced.find()) {
                json = fenced.group(1);
            }
        }
        try {
            return objectMapper.readValue(json, ModelInsight.class);
        } catch (JsonProcessingException e) {
            throw new InsightException("DIAL reply is not the expected JSON", e);
        }
    }

    private static Severity toSeverity(String value) {
        if (value == null) {
            return Severity.MEDIUM;
        }
        try {
            return Severity.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return Severity.MEDIUM;
        }
    }

    private static BigDecimal toConfidence(Double value) {
        if (value == null || value.isNaN()) {
            return null;
        }
        double clamped = Math.max(0, Math.min(1, value));
        return BigDecimal.valueOf(clamped).setScale(2, RoundingMode.HALF_UP);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** The JSON object described by {@link InsightSchema}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record ModelInsight(String summary, String rootCause, String suggestedFix, String severity, Double confidence) {
    }
}
