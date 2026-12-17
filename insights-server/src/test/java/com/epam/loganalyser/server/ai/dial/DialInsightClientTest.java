package com.epam.loganalyser.server.ai.dial;

import com.epam.loganalyser.server.ai.ChatClient;
import com.epam.loganalyser.server.ai.ChatCompletion;
import com.epam.loganalyser.server.ai.ChatMessage;
import com.epam.loganalyser.server.ai.ChatOptions;
import com.epam.loganalyser.server.ai.ErrorContext;
import com.epam.loganalyser.server.ai.InsightException;
import com.epam.loganalyser.server.ai.InsightResult;
import com.epam.loganalyser.server.ai.PromptBuilder;
import com.epam.loganalyser.server.ai.TokenUsage;
import com.epam.loganalyser.server.domain.LlmPurpose;
import com.epam.loganalyser.server.domain.Severity;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DialInsightClientTest {

    private static final ErrorContext NPE = new ErrorContext("order-service", "java.lang.NullPointerException",
            "Checkout failed", "java.lang.NullPointerException\n\tat com.shop.CheckoutService.checkout(CheckoutService.java:42)",
            "0123456789abcdef");

    @Mock
    private ChatClient chatClient;

    private DialInsightClient client;

    @BeforeEach
    void setUp() {
        client = new DialInsightClient(chatClient, new PromptBuilder(), new ObjectMapper());
    }

    @Test
    void asksForStructuredInsightLabelledForObservability() {
        givenReply("""
                {"summary":"s","rootCause":"r","suggestedFix":"f","severity":"LOW","confidence":0.5}""");

        client.explain(NPE);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ChatMessage>> messages = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<ChatOptions> options = ArgumentCaptor.forClass(ChatOptions.class);
        verify(chatClient).complete(messages.capture(), options.capture());
        assertThat(messages.getValue()).extracting(ChatMessage::role)
                .containsExactly(ChatMessage.Role.SYSTEM, ChatMessage.Role.USER);
        assertThat(messages.getValue().get(1).content()).contains("CheckoutService").contains("<error_data>");
        assertThat(options.getValue()).isEqualTo(new ChatOptions(LlmPurpose.ANALYSIS, "0123456789abcdef",
                PromptBuilder.PROMPT_VERSION, InsightSchema.definition()));
    }

    @Test
    void parsesInsightAndCarriesModelAndMaskedValues() {
        givenReply("""
                {"summary":" Cart is null at checkout. ","rootCause":"CheckoutService.checkout does not check the cart.","suggestedFix":"Validate the cart before checkout.","severity":"high","confidence":0.876}""",
                "gpt-test-2024", 2);

        InsightResult result = client.explain(NPE);

        assertThat(result.summary()).isEqualTo("Cart is null at checkout.");
        assertThat(result.rootCause()).contains("CheckoutService.checkout");
        assertThat(result.suggestedFix()).isEqualTo("Validate the cart before checkout.");
        assertThat(result.severity()).isEqualTo(Severity.HIGH);
        assertThat(result.confidence()).isEqualTo(new BigDecimal("0.88"));
        assertThat(result.model()).isEqualTo("gpt-test-2024");
        assertThat(result.maskedValues()).isEqualTo(2);
    }

    @Test
    void acceptsJsonInsideCodeFenceWhenStructuredOutputIsOff() {
        givenReply("""
                ```json
                {"summary":"s","rootCause":"r","suggestedFix":"f","severity":"LOW","confidence":0.5}
                ```""");

        InsightResult result = client.explain(NPE);

        assertThat(result.summary()).isEqualTo("s");
        assertThat(result.severity()).isEqualTo(Severity.LOW);
    }

    @Test
    void keepsCodeFencesInsideFieldsOfAPlainJsonReply() {
        givenReply("""
                {"summary":"s","rootCause":"r","suggestedFix":"Guard the call:\\n```java\\nif (order != null) { ... }\\n```",
                 "severity":"HIGH","confidence":0.8}""");

        InsightResult result = client.explain(NPE);

        assertThat(result.suggestedFix()).contains("```java").contains("if (order != null)");
        assertThat(result.severity()).isEqualTo(Severity.HIGH);
    }

    @Test
    void fallsBackToMediumForUnknownSeverity() {
        givenReply("""
                {"summary":"s","rootCause":"r","suggestedFix":"f","severity":"SEVERE"}""");

        InsightResult result = client.explain(NPE);

        assertThat(result.severity()).isEqualTo(Severity.MEDIUM);
        assertThat(result.confidence()).isNull();
    }

    @Test
    void clampsConfidenceToZeroToOne() {
        givenReply("""
                {"summary":"s","rootCause":"r","suggestedFix":"f","severity":"LOW","confidence":7}""");

        assertThat(client.explain(NPE).confidence()).isEqualTo(new BigDecimal("1.00"));
    }

    @Test
    void failsOnNonJsonReply() {
        givenReply("I think the cart is null.");

        assertThatThrownBy(() -> client.explain(NPE))
                .isInstanceOf(InsightException.class)
                .hasMessageContaining("not the expected JSON");
    }

    @Test
    void failsWhenFieldsAreMissing() {
        givenReply("{\"summary\":\"s\"}");

        assertThatThrownBy(() -> client.explain(NPE))
                .isInstanceOf(InsightException.class)
                .hasMessageContaining("missing");
    }

    @Test
    void failsWhenFieldsAreBlank() {
        givenReply("""
                {"summary":"s","rootCause":"  ","suggestedFix":"f","severity":"LOW","confidence":0.5}""");

        assertThatThrownBy(() -> client.explain(NPE))
                .isInstanceOf(InsightException.class)
                .hasMessageContaining("missing");
    }

    @Test
    void chatFailuresPropagate() {
        when(chatClient.complete(anyList(), any())).thenThrow(new InsightException("DIAL returned HTTP 503"));

        assertThatThrownBy(() -> client.explain(NPE))
                .isInstanceOf(InsightException.class)
                .hasMessage("DIAL returned HTTP 503");
    }

    private void givenReply(String content) {
        givenReply(content, "gpt-test", 0);
    }

    private void givenReply(String content, String model, int maskedValues) {
        when(chatClient.complete(anyList(), any()))
                .thenReturn(new ChatCompletion(content, model, new TokenUsage(100, 20), maskedValues));
    }
}
