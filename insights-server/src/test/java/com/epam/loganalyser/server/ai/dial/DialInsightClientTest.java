package com.epam.loganalyser.server.ai.dial;

import com.epam.loganalyser.server.ai.ErrorContext;
import com.epam.loganalyser.server.ai.AiProperties;
import com.epam.loganalyser.server.ai.InsightException;
import com.epam.loganalyser.server.ai.InsightResult;
import com.epam.loganalyser.server.ai.PromptBuilder;
import com.epam.loganalyser.server.domain.Severity;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class DialInsightClientTest {

    private static final String COMPLETIONS_URL =
            "https://dial.example/openai/deployments/gpt-test/chat/completions?api-version=2024-02-01";

    private static final ErrorContext NPE = new ErrorContext("order-service", "java.lang.NullPointerException",
            "Checkout failed", "java.lang.NullPointerException\n\tat com.shop.CheckoutService.checkout(CheckoutService.java:42)");

    private MockRestServiceServer server;
    private DialInsightClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        AiProperties properties = new AiProperties("dial",
                new AiProperties.Dial("https://dial.example", "test-key", "gpt-test", "2024-02-01"));
        client = new DialInsightClient(builder, new PromptBuilder(), new ObjectMapper(), properties);
    }

    @Test
    void sendsChatRequestAndParsesInsight() {
        server.expect(requestTo(COMPLETIONS_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Api-Key", "test-key"))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[1].content").value(containsString("CheckoutService")))
                .andRespond(withSuccess(reply("""
                        {"summary":"Cart is null at checkout.","rootCause":"CheckoutService.checkout does not check the cart.","suggestedFix":"Validate the cart before checkout.","severity":"high","confidence":0.876}"""),
                        MediaType.APPLICATION_JSON));

        InsightResult result = client.explain(NPE);

        assertThat(result.summary()).isEqualTo("Cart is null at checkout.");
        assertThat(result.rootCause()).contains("CheckoutService.checkout");
        assertThat(result.suggestedFix()).isEqualTo("Validate the cart before checkout.");
        assertThat(result.severity()).isEqualTo(Severity.HIGH);
        assertThat(result.confidence()).isEqualTo(new BigDecimal("0.88"));
        assertThat(result.model()).isEqualTo("gpt-test-2024");
        server.verify();
    }

    @Test
    void acceptsJsonInsideCodeFence() {
        server.expect(requestTo(COMPLETIONS_URL))
                .andRespond(withSuccess(reply("""
                        ```json
                        {"summary":"s","rootCause":"r","suggestedFix":"f","severity":"LOW","confidence":0.5}
                        ```"""), MediaType.APPLICATION_JSON));

        InsightResult result = client.explain(NPE);

        assertThat(result.summary()).isEqualTo("s");
        assertThat(result.severity()).isEqualTo(Severity.LOW);
    }

    @Test
    void fallsBackToMediumForUnknownSeverity() {
        server.expect(requestTo(COMPLETIONS_URL))
                .andRespond(withSuccess(reply("""
                        {"summary":"s","rootCause":"r","suggestedFix":"f","severity":"SEVERE"}"""),
                        MediaType.APPLICATION_JSON));

        InsightResult result = client.explain(NPE);

        assertThat(result.severity()).isEqualTo(Severity.MEDIUM);
        assertThat(result.confidence()).isNull();
    }

    @Test
    void failsOnHttpError() {
        server.expect(requestTo(COMPLETIONS_URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.explain(NPE))
                .isInstanceOf(InsightException.class)
                .hasMessageContaining("401");
    }

    @Test
    void failsOnNonJsonReply() {
        server.expect(requestTo(COMPLETIONS_URL))
                .andRespond(withSuccess(reply("I think the cart is null."), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.explain(NPE))
                .isInstanceOf(InsightException.class)
                .hasMessageContaining("not the expected JSON");
    }

    @Test
    void failsWhenFieldsAreMissing() {
        server.expect(requestTo(COMPLETIONS_URL))
                .andRespond(withSuccess(reply("{\"summary\":\"s\"}"), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.explain(NPE))
                .isInstanceOf(InsightException.class)
                .hasMessageContaining("missing");
    }

    @Test
    void requiresApiKey() {
        AiProperties properties = new AiProperties("dial",
                new AiProperties.Dial("https://dial.example", " ", "gpt-test", null));

        assertThatThrownBy(() -> new DialInsightClient(RestClient.builder(), new PromptBuilder(), new ObjectMapper(), properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DIAL_API_KEY");
    }

    /** Wraps the model's text in a chat completions response. */
    private static String reply(String content) {
        try {
            String escaped = new ObjectMapper().writeValueAsString(content);
            return """
                    {"model":"gpt-test-2024","choices":[{"index":0,"message":{"role":"assistant","content":%s}}]}
                    """.formatted(escaped);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
