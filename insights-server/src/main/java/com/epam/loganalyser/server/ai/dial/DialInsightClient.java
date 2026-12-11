package com.epam.loganalyser.server.ai.dial;

import com.epam.loganalyser.server.ai.AiProperties;
import com.epam.loganalyser.server.ai.ErrorContext;
import com.epam.loganalyser.server.ai.InsightClient;
import com.epam.loganalyser.server.ai.InsightException;
import com.epam.loganalyser.server.ai.InsightResult;
import com.epam.loganalyser.server.ai.PromptBuilder;
import com.epam.loganalyser.server.domain.Severity;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Explains errors with an LLM through EPAM DIAL's Azure OpenAI-compatible chat completions API.
 */
@Component
@ConditionalOnProperty(name = "insight.ai.provider", havingValue = "dial")
public class DialInsightClient implements InsightClient {

    private static final Pattern CODE_FENCE = Pattern.compile("```(?:json)?\\s*(.*?)\\s*```", Pattern.DOTALL);

    private final RestClient restClient;
    private final PromptBuilder promptBuilder;
    private final ObjectMapper objectMapper;
    private final AiProperties.Dial dial;

    public DialInsightClient(RestClient.Builder restClientBuilder, PromptBuilder promptBuilder,
                             ObjectMapper objectMapper, AiProperties properties) {
        this.dial = properties.dial();
        requireSet(dial.url(), "DIAL_URL");
        requireSet(dial.apiKey(), "DIAL_API_KEY");
        requireSet(dial.model(), "DIAL_MODEL");
        this.restClient = restClientBuilder
                .baseUrl(dial.url())
                .defaultHeader("Api-Key", dial.apiKey())
                .build();
        this.promptBuilder = promptBuilder;
        this.objectMapper = objectMapper;
    }

    @Override
    public InsightResult explain(ErrorContext error) {
        ChatRequest request = new ChatRequest(List.of(
                new ChatMessage("system", promptBuilder.systemPrompt()),
                new ChatMessage("user", promptBuilder.userPrompt(error))));

        ChatResponse response;
        try {
            response = restClient.post()
                    .uri(uri -> {
                        uri.path("/openai/deployments/{model}/chat/completions");
                        if (dial.apiVersion() != null && !dial.apiVersion().isBlank()) {
                            uri.queryParam("api-version", dial.apiVersion());
                        }
                        return uri.build(dial.model());
                    })
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(ChatResponse.class);
        } catch (RestClientResponseException e) {
            throw new InsightException("DIAL returned HTTP " + e.getStatusCode().value(), e);
        } catch (RestClientException e) {
            throw new InsightException("DIAL call failed: " + e.getMessage(), e);
        }

        return toResult(response);
    }

    private InsightResult toResult(ChatResponse response) {
        if (response == null || response.choices() == null || response.choices().isEmpty()
                || response.choices().getFirst().message() == null) {
            throw new InsightException("DIAL returned no choices");
        }
        String content = response.choices().getFirst().message().content();
        ModelInsight insight = parse(content);
        if (isBlank(insight.summary()) || isBlank(insight.rootCause()) || isBlank(insight.suggestedFix())) {
            throw new InsightException("DIAL reply is missing summary, rootCause or suggestedFix");
        }
        return new InsightResult(
                insight.summary(),
                insight.rootCause(),
                insight.suggestedFix(),
                toSeverity(insight.severity()),
                toConfidence(insight.confidence()),
                isBlank(response.model()) ? dial.model() : response.model());
    }

    private ModelInsight parse(String content) {
        if (isBlank(content)) {
            throw new InsightException("DIAL reply is empty");
        }
        // Models sometimes wrap JSON in a markdown code fence despite being told not to
        Matcher fenced = CODE_FENCE.matcher(content);
        String json = fenced.find() ? fenced.group(1) : content.strip();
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
        if (value == null) {
            return null;
        }
        double clamped = Math.max(0, Math.min(1, value));
        return BigDecimal.valueOf(clamped).setScale(2, RoundingMode.HALF_UP);
    }

    private static void requireSet(String value, String name) {
        if (isBlank(value)) {
            throw new IllegalStateException(name + " must be set when insight.ai.provider=dial");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    record ChatRequest(List<ChatMessage> messages) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChatMessage(String role, String content) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChatResponse(String model, List<Choice> choices) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Choice(ChatMessage message) {
    }

    /** The JSON object the system prompt asks the model to return. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record ModelInsight(String summary, String rootCause, String suggestedFix, String severity, Double confidence) {
    }
}
