package com.epam.loganalyser.server.ai.dial;

import com.epam.loganalyser.server.ai.AiProperties;
import com.epam.loganalyser.server.ai.ChatClient;
import com.epam.loganalyser.server.ai.ChatCompletion;
import com.epam.loganalyser.server.ai.ChatMessage;
import com.epam.loganalyser.server.ai.ChatOptions;
import com.epam.loganalyser.server.ai.InsightException;
import com.epam.loganalyser.server.ai.ResponseSchema;
import com.epam.loganalyser.server.ai.TokenUsage;
import com.epam.loganalyser.server.ai.ToolCall;
import com.epam.loganalyser.server.ai.ToolDefinition;
import com.epam.loganalyser.server.guard.masking.MaskedText;
import com.epam.loganalyser.server.guard.masking.SensitiveDataMasker;
import com.epam.loganalyser.server.observability.LlmCallMetrics;
import com.epam.loganalyser.server.observability.LlmCallRecorder;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Chat completions through EPAM DIAL's Azure OpenAI-compatible API. The single place where chat requests leave
 * the application: every message is masked here, and every call, failed or not, is recorded.
 */
@Component
@ConditionalOnProperty(name = "insight.ai.provider", havingValue = "dial")
public class DialChatClient implements ChatClient {

    private final RestClient restClient;
    private final AiProperties.Dial dial;
    private final SensitiveDataMasker masker;
    private final LlmCallRecorder recorder;
    private final Clock clock;

    public DialChatClient(RestClient.Builder restClientBuilder, AiProperties properties, SensitiveDataMasker masker,
                          LlmCallRecorder recorder, Clock clock) {
        this.dial = properties.dial();
        requireSet(dial.url(), "DIAL_URL");
        requireSet(dial.apiKey(), "DIAL_API_KEY");
        requireSet(dial.model(), "DIAL_MODEL");
        this.restClient = restClientBuilder
                .baseUrl(dial.url())
                .defaultHeader("Api-Key", dial.apiKey())
                .build();
        this.masker = masker;
        this.recorder = recorder;
        this.clock = clock;
    }

    @Override
    public ChatCompletion complete(List<ChatMessage> messages, ChatOptions options) {
        List<WireMessage> wireMessages = new ArrayList<>(messages.size());
        int maskedValues = 0;
        for (ChatMessage message : messages) {
            MaskedText masked = masker.mask(message.content());
            maskedValues += masked.replacements();
            wireMessages.add(toWire(message, masked.text()));
        }
        WireRequest request = new WireRequest(wireMessages, dial.temperature(), dial.maxTokens(),
                responseFormat(options.responseSchema()), tools(options.tools()));

        long started = clock.millis();
        WireResponse response;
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
                    .body(WireResponse.class);
        } catch (RestClientResponseException e) {
            record(options, dial.model(), TokenUsage.UNKNOWN, started, false);
            throw new InsightException("DIAL returned HTTP " + e.getStatusCode().value(), e);
        } catch (RestClientException e) {
            record(options, dial.model(), TokenUsage.UNKNOWN, started, false);
            throw new InsightException("DIAL call failed: " + e.getMessage(), e);
        }

        String model = response == null || isBlank(response.model()) ? dial.model() : response.model();
        TokenUsage usage = response == null || response.usage() == null
                ? TokenUsage.UNKNOWN
                : new TokenUsage(response.usage().promptTokens(), response.usage().completionTokens());
        WireReply reply;
        List<ToolCall> toolCalls;
        try {
            reply = replyOf(response);
            toolCalls = toolCallsOf(reply);
            if (toolCalls.isEmpty() && isBlank(reply.content())) {
                throw new InsightException("DIAL reply is empty");
            }
        } catch (InsightException e) {
            record(options, model, usage, started, false);
            throw e;
        }
        record(options, model, usage, started, true);
        return new ChatCompletion(reply.content(), model, usage, maskedValues, toolCalls);
    }

    private WireReply replyOf(WireResponse response) {
        if (response == null || response.choices() == null || response.choices().isEmpty()
                || response.choices().getFirst().message() == null) {
            throw new InsightException("DIAL returned no choices");
        }
        WireChoice choice = response.choices().getFirst();
        if (!isBlank(choice.message().refusal())) {
            throw new InsightException("The model refused to answer: " + choice.message().refusal());
        }
        if ("length".equals(choice.finishReason())) {
            throw new InsightException("DIAL reply was cut off at the max-tokens limit of " + dial.maxTokens());
        }
        if ("content_filter".equals(choice.finishReason())) {
            throw new InsightException("DIAL reply was blocked by the content filter");
        }
        return choice.message();
    }

    private static List<ToolCall> toolCallsOf(WireReply reply) {
        if (reply.toolCalls() == null) {
            return List.of();
        }
        List<ToolCall> calls = new ArrayList<>(reply.toolCalls().size());
        for (WireToolCall call : reply.toolCalls()) {
            if (call == null || isBlank(call.id()) || call.function() == null || isBlank(call.function().name())) {
                throw new InsightException("DIAL returned a tool call without id or name");
            }
            calls.add(new ToolCall(call.id(), call.function().name(), call.function().arguments()));
        }
        return calls;
    }

    private static WireMessage toWire(ChatMessage message, String maskedContent) {
        List<WireToolCall> toolCalls = message.toolCalls().isEmpty() ? null : message.toolCalls().stream()
                .map(call -> new WireToolCall(call.id(), "function", new WireFunctionCall(call.name(), call.arguments())))
                .toList();
        return new WireMessage(message.role().name().toLowerCase(Locale.ROOT), maskedContent, toolCalls,
                message.toolCallId());
    }

    private static List<WireTool> tools(List<ToolDefinition> tools) {
        if (tools.isEmpty()) {
            return null;
        }
        return tools.stream()
                .map(tool -> new WireTool("function",
                        new WireFunction(tool.name(), tool.description(), tool.parameters())))
                .toList();
    }

    private Object responseFormat(ResponseSchema schema) {
        if (schema == null) {
            return null;
        }
        return switch (dial.responseFormat()) {
            case JSON_SCHEMA -> new JsonSchemaFormat(new JsonSchemaSpec(schema.name(), true, schema.schema()));
            case JSON_OBJECT -> new TypeOnlyFormat("json_object");
            case NONE -> null;
        };
    }

    private void record(ChatOptions options, String model, TokenUsage usage, long started, boolean success) {
        recorder.record(new LlmCallMetrics(options.purpose(), options.fingerprint(), model, options.promptVersion(),
                usage, clock.millis() - started, success));
    }

    private static void requireSet(String value, String name) {
        if (isBlank(value)) {
            throw new IllegalStateException(name + " must be set when insight.ai.provider=dial");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record WireRequest(
            List<WireMessage> messages,
            Double temperature,
            @JsonProperty("max_tokens") Integer maxTokens,
            @JsonProperty("response_format") Object responseFormat,
            List<WireTool> tools) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record WireMessage(
            String role,
            String content,
            @JsonProperty("tool_calls") List<WireToolCall> toolCalls,
            @JsonProperty("tool_call_id") String toolCallId) {
    }

    record WireTool(String type, WireFunction function) {
    }

    record WireFunction(String name, String description, JsonNode parameters) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record WireToolCall(String id, String type, WireFunctionCall function) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record WireFunctionCall(String name, String arguments) {
    }

    record TypeOnlyFormat(String type) {
    }

    record JsonSchemaFormat(String type, @JsonProperty("json_schema") JsonSchemaSpec jsonSchema) {

        JsonSchemaFormat(JsonSchemaSpec jsonSchema) {
            this("json_schema", jsonSchema);
        }
    }

    record JsonSchemaSpec(String name, boolean strict, JsonNode schema) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record WireResponse(String model, List<WireChoice> choices, WireUsage usage) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record WireChoice(WireReply message, @JsonProperty("finish_reason") String finishReason) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record WireReply(String role, String content, String refusal,
                     @JsonProperty("tool_calls") List<WireToolCall> toolCalls) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record WireUsage(@JsonProperty("prompt_tokens") Integer promptTokens,
                     @JsonProperty("completion_tokens") Integer completionTokens) {
    }
}
