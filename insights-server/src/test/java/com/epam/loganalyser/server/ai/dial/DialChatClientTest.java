package com.epam.loganalyser.server.ai.dial;

import com.epam.loganalyser.server.ai.AiProperties;
import com.epam.loganalyser.server.ai.ChatCompletion;
import com.epam.loganalyser.server.ai.ChatMessage;
import com.epam.loganalyser.server.ai.ChatOptions;
import com.epam.loganalyser.server.ai.InsightException;
import com.epam.loganalyser.server.ai.TokenUsage;
import com.epam.loganalyser.server.domain.LlmPurpose;
import com.epam.loganalyser.server.guard.masking.SensitiveDataMasker;
import com.epam.loganalyser.server.observability.LlmCallMetrics;
import com.epam.loganalyser.server.observability.LlmCallRecorder;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class DialChatClientTest {

    private static final String COMPLETIONS_URL =
            "https://dial.example/openai/deployments/gpt-test/chat/completions?api-version=2024-02-01";

    private static final List<ChatMessage> MESSAGES = List.of(
            ChatMessage.system("You explain errors."),
            ChatMessage.user("Checkout failed for jane.doe@example.com with password=Winter2026!"));

    private static final ChatOptions OPTIONS = new ChatOptions(LlmPurpose.ANALYSIS, "0123456789abcdef",
            "insight-v2", InsightSchema.definition());

    @Mock
    private LlmCallRecorder recorder;

    private MockRestServiceServer server;

    @Test
    void sendsMaskedMessagesWithSamplingLimitsAndJsonSchema() {
        DialChatClient client = client(AiProperties.ResponseFormat.JSON_SCHEMA);
        server.expect(requestTo(COMPLETIONS_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Api-Key", "test-key"))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[1].role").value("user"))
                .andExpect(jsonPath("$.messages[1].content").value(containsString("[EMAIL]")))
                .andExpect(jsonPath("$.messages[1].content").value(containsString("password=[SECRET]")))
                .andExpect(content().string(not(containsString("jane.doe@example.com"))))
                .andExpect(content().string(not(containsString("Winter2026"))))
                .andExpect(jsonPath("$.temperature").value(0.1))
                .andExpect(jsonPath("$.max_tokens").value(800))
                .andExpect(jsonPath("$.response_format.type").value("json_schema"))
                .andExpect(jsonPath("$.response_format.json_schema.name").value(InsightSchema.NAME))
                .andExpect(jsonPath("$.response_format.json_schema.strict").value(true))
                .andExpect(jsonPath("$.response_format.json_schema.schema.required.length()").value(5))
                .andExpect(jsonPath("$.response_format.json_schema.schema.additionalProperties").value(false))
                .andRespond(withSuccess(reply("{\"summary\":\"s\"}", "stop"), MediaType.APPLICATION_JSON));

        ChatCompletion completion = client.complete(MESSAGES, OPTIONS);

        assertThat(completion.content()).isEqualTo("{\"summary\":\"s\"}");
        assertThat(completion.model()).isEqualTo("gpt-test-2024");
        assertThat(completion.usage()).isEqualTo(new TokenUsage(120, 30));
        assertThat(completion.maskedValues()).isEqualTo(2);
        server.verify();
    }

    @Test
    void sendsJsonObjectFormatWhenSchemaIsNotSupported() {
        DialChatClient client = client(AiProperties.ResponseFormat.JSON_OBJECT);
        server.expect(requestTo(COMPLETIONS_URL))
                .andExpect(jsonPath("$.response_format.type").value("json_object"))
                .andExpect(jsonPath("$.response_format.json_schema").doesNotExist())
                .andRespond(withSuccess(reply("{}", "stop"), MediaType.APPLICATION_JSON));

        client.complete(MESSAGES, OPTIONS);

        server.verify();
    }

    @Test
    void omitsResponseFormatWhenOffOrNoSchemaIsGiven() {
        DialChatClient client = client(AiProperties.ResponseFormat.NONE);
        server.expect(requestTo(COMPLETIONS_URL))
                .andExpect(jsonPath("$.response_format").doesNotExist())
                .andRespond(withSuccess(reply("{}", "stop"), MediaType.APPLICATION_JSON));

        client.complete(MESSAGES, OPTIONS);

        server.verify();
    }

    @Test
    void omitsTemperatureWhenNotConfigured() {
        DialChatClient client = client(new AiProperties.Dial("https://dial.example", "test-key", "gpt-test",
                "2024-02-01", null, 300, AiProperties.ResponseFormat.JSON_SCHEMA));
        server.expect(requestTo(COMPLETIONS_URL))
                .andExpect(jsonPath("$.temperature").doesNotExist())
                .andExpect(jsonPath("$.max_tokens").value(300))
                .andRespond(withSuccess(reply("{}", "stop"), MediaType.APPLICATION_JSON));

        client.complete(MESSAGES, new ChatOptions(LlmPurpose.ANALYSIS, null, null, null));

        server.verify();
    }

    @Test
    void recordsUsageLatencyAndLabelsOfSuccessfulCall() {
        DialChatClient client = client(AiProperties.ResponseFormat.JSON_SCHEMA);
        server.expect(requestTo(COMPLETIONS_URL))
                .andRespond(withSuccess(reply("{}", "stop"), MediaType.APPLICATION_JSON));

        client.complete(MESSAGES, OPTIONS);

        assertThat(recorded()).isEqualTo(new LlmCallMetrics(LlmPurpose.ANALYSIS, "0123456789abcdef",
                "gpt-test-2024", "insight-v2", new TokenUsage(120, 30), 0, true));
    }

    @Test
    void recordsAndReportsHttpErrors() {
        DialChatClient client = client(AiProperties.ResponseFormat.JSON_SCHEMA);
        server.expect(requestTo(COMPLETIONS_URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.complete(MESSAGES, OPTIONS))
                .isInstanceOf(InsightException.class)
                .hasMessageContaining("401");
        LlmCallMetrics metrics = recorded();
        assertThat(metrics.success()).isFalse();
        assertThat(metrics.model()).isEqualTo("gpt-test");
        assertThat(metrics.usage()).isEqualTo(TokenUsage.UNKNOWN);
    }

    @Test
    void failsAndRecordsWhenReplyIsCutOffAtMaxTokens() {
        DialChatClient client = client(AiProperties.ResponseFormat.JSON_SCHEMA);
        server.expect(requestTo(COMPLETIONS_URL))
                .andRespond(withSuccess(reply("{\"summary\":\"s", "length"), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.complete(MESSAGES, OPTIONS))
                .isInstanceOf(InsightException.class)
                .hasMessageContaining("max-tokens");
        LlmCallMetrics metrics = recorded();
        assertThat(metrics.success()).isFalse();
        assertThat(metrics.usage()).isEqualTo(new TokenUsage(120, 30));
    }

    @Test
    void failsOnRefusal() {
        DialChatClient client = client(AiProperties.ResponseFormat.JSON_SCHEMA);
        server.expect(requestTo(COMPLETIONS_URL)).andRespond(withSuccess("""
                {"model":"gpt-test-2024","choices":[{"message":{"role":"assistant","content":null,
                 "refusal":"I can't help with that."},"finish_reason":"stop"}]}""", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.complete(MESSAGES, OPTIONS))
                .isInstanceOf(InsightException.class)
                .hasMessageContaining("refused");
    }

    @Test
    void failsWhenThereAreNoChoices() {
        DialChatClient client = client(AiProperties.ResponseFormat.JSON_SCHEMA);
        server.expect(requestTo(COMPLETIONS_URL))
                .andRespond(withSuccess("{\"model\":\"gpt-test\",\"choices\":[]}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.complete(MESSAGES, OPTIONS))
                .isInstanceOf(InsightException.class)
                .hasMessageContaining("no choices");
        assertThat(recorded().success()).isFalse();
    }

    @Test
    void failsOnEmptyContent() {
        DialChatClient client = client(AiProperties.ResponseFormat.JSON_SCHEMA);
        server.expect(requestTo(COMPLETIONS_URL))
                .andRespond(withSuccess(reply(" ", "stop"), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.complete(MESSAGES, OPTIONS))
                .isInstanceOf(InsightException.class)
                .hasMessageContaining("empty");
    }

    @Test
    void requiresApiKey() {
        AiProperties properties = new AiProperties("dial",
                new AiProperties.Dial("https://dial.example", " ", "gpt-test", null, null, null, null), null);

        assertThatThrownBy(() -> new DialChatClient(RestClient.builder(), properties, new SensitiveDataMasker(),
                recorder, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DIAL_API_KEY");
    }

    private DialChatClient client(AiProperties.ResponseFormat format) {
        return client(new AiProperties.Dial("https://dial.example", "test-key", "gpt-test", "2024-02-01",
                0.1, null, format));
    }

    private DialChatClient client(AiProperties.Dial dial) {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        Clock clock = Clock.fixed(Instant.parse("2026-12-17T10:00:00Z"), ZoneOffset.UTC);
        return new DialChatClient(builder, new AiProperties("dial", dial, null), new SensitiveDataMasker(),
                recorder, clock);
    }

    private LlmCallMetrics recorded() {
        ArgumentCaptor<LlmCallMetrics> metrics = ArgumentCaptor.forClass(LlmCallMetrics.class);
        verify(recorder).record(metrics.capture());
        return metrics.getValue();
    }

    /** Wraps the model's text in a chat completions response with a usage block. */
    private static String reply(String content, String finishReason) {
        try {
            String escaped = new ObjectMapper().writeValueAsString(content);
            return """
                    {"model":"gpt-test-2024",
                     "choices":[{"index":0,"message":{"role":"assistant","content":%s},"finish_reason":"%s"}],
                     "usage":{"prompt_tokens":120,"completion_tokens":30,"total_tokens":150}}
                    """.formatted(escaped, finishReason);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
