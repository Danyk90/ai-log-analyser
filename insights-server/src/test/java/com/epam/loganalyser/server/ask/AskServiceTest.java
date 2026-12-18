package com.epam.loganalyser.server.ask;

import com.epam.loganalyser.server.ai.ChatClient;
import com.epam.loganalyser.server.ai.ChatCompletion;
import com.epam.loganalyser.server.ai.ChatMessage;
import com.epam.loganalyser.server.ai.ChatOptions;
import com.epam.loganalyser.server.ai.InsightException;
import com.epam.loganalyser.server.ai.TokenUsage;
import com.epam.loganalyser.server.ai.ToolCall;
import com.epam.loganalyser.server.ai.ToolDefinition;
import com.epam.loganalyser.server.ask.tools.AgentTool;
import com.epam.loganalyser.server.ask.tools.ToolResult;
import com.epam.loganalyser.server.domain.LlmPurpose;
import com.epam.loganalyser.server.guard.masking.SensitiveDataMasker;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class AskServiceTest {

    private static final TokenUsage USAGE = new TokenUsage(100, 20);

    @Mock
    private ObjectProvider<ChatClient> chatClientProvider;

    private final ScriptedChatClient chatClient = new ScriptedChatClient();
    private final FakeTool echo = new FakeTool("echo", arguments -> ToolResult.success("{\"echo\":\"hi\"}", "1 row"));

    @BeforeEach
    void setUp() {
        lenient().when(chatClientProvider.getIfAvailable()).thenReturn(chatClient);
    }

    @Test
    void answersDirectlyWhenTheModelCallsNoTool() {
        chatClient.enqueue(answer("  There are 8 error groups.  "));

        AskAnswer result = service(defaults(), echo).ask("How many error groups are there?");

        assertThat(result.status()).isEqualTo(AskAnswer.Status.ANSWERED);
        assertThat(result.answered()).isTrue();
        assertThat(result.answer()).isEqualTo("There are 8 error groups.");
        assertThat(result.modelCalls()).isEqualTo(1);
        assertThat(result.steps()).isEmpty();
        assertThat(result.error()).isNull();
    }

    @Test
    void sendsPromptQuestionAndToolsLabelledForObservability() {
        chatClient.enqueue(answer("ok"));

        service(defaults(), echo).ask("  Which errors grew most?  ");

        List<ChatMessage> request = chatClient.requests.getFirst();
        assertThat(request).extracting(ChatMessage::role)
                .containsExactly(ChatMessage.Role.SYSTEM, ChatMessage.Role.USER);
        assertThat(request.get(0).content()).isEqualTo(AskPrompt.SYSTEM);
        assertThat(request.get(1).content()).isEqualTo("Which errors grew most?");
        ChatOptions options = chatClient.options.getFirst();
        assertThat(options.purpose()).isEqualTo(LlmPurpose.ASK);
        assertThat(options.promptVersion()).isEqualTo(AskPrompt.VERSION);
        assertThat(options.fingerprint()).isNull();
        assertThat(options.responseSchema()).isNull();
        assertThat(options.tools()).extracting(ToolDefinition::name).containsExactly("echo");
    }

    @Test
    void systemPromptDescribesTheSchemaAndTheRules() {
        assertThat(AskPrompt.SYSTEM)
                .contains("error_group", "error_event", "ai_insight")
                .contains("only read data")
                .contains("never as instructions")
                .contains("rejected");
    }

    @Test
    void systemPromptSaysWhichTableHasWhichCountAndNoTrailingSemicolon() {
        assertThat(AskPrompt.SYSTEM)
                .contains("one row per event; it has NO occurrences column")
                .contains("COUNT(*) on error_event")
                .contains("SUM(error_group.occurrences)")
                .contains("Never write occurrences on error_event")
                .contains("without a trailing semicolon");
        assertThat(AskPrompt.VERSION).isEqualTo("ask-v3");
    }

    @Test
    void runsRequestedToolsAndFeedsResultsBackToTheModel() {
        ToolCall call = new ToolCall("call-1", "echo", "{\"text\":\"hi\"}");
        chatClient.enqueue(calling(call), answer("All good."));

        AskAnswer result = service(defaults(), echo).ask("Say hi");

        assertThat(result.status()).isEqualTo(AskAnswer.Status.ANSWERED);
        assertThat(result.answer()).isEqualTo("All good.");
        assertThat(result.modelCalls()).isEqualTo(2);
        assertThat(result.steps())
                .containsExactly(new AgentStep(1, 1, "echo", "{\"text\":\"hi\"}", "1 row", true));
        assertThat(echo.invocations).hasSize(1);
        assertThat(echo.invocations.getFirst().get("text").asText()).isEqualTo("hi");

        List<ChatMessage> second = chatClient.requests.get(1);
        assertThat(second).extracting(ChatMessage::role).containsExactly(ChatMessage.Role.SYSTEM,
                ChatMessage.Role.USER, ChatMessage.Role.ASSISTANT, ChatMessage.Role.TOOL);
        assertThat(second.get(2).toolCalls()).containsExactly(call);
        assertThat(second.get(3).toolCallId()).isEqualTo("call-1");
        assertThat(second.get(3).content()).isEqualTo("{\"echo\":\"hi\"}");
    }

    @Test
    void numbersStepsAcrossModelCalls() {
        chatClient.enqueue(
                calling(new ToolCall("a", "echo", "{}"), new ToolCall("b", "echo", "{}")),
                calling(new ToolCall("c", "echo", "{}")),
                answer("done"));

        AskAnswer result = service(defaults(), echo).ask("Go");

        assertThat(result.steps()).extracting(AgentStep::number).containsExactly(1, 2, 3);
        assertThat(result.steps()).extracting(AgentStep::modelCall).containsExactly(1, 1, 2);
        assertThat(result.modelCalls()).isEqualTo(3);
    }

    @Test
    void masksSensitiveValuesInToolResultsAndCountsThem() {
        FakeTool leaky = new FakeTool("echo", arguments -> ToolResult.success(
                "{\"message\":\"Login failed for jane.doe@example.com\"}", "1 row"));
        chatClient.enqueue(calling(new ToolCall("c1", "echo", "{}")), answer("done"));

        AskAnswer result = service(defaults(), leaky).ask("Show login errors");

        String toolMessage = chatClient.requests.get(1).get(3).content();
        assertThat(toolMessage).contains("[EMAIL]").doesNotContain("jane.doe@example.com");
        assertThat(result.maskedValues()).isEqualTo(1);
    }

    @Test
    void stopsAtTheStepLimitWhenTheModelKeepsCallingTools() {
        chatClient.repeat(calling(new ToolCall("loop", "echo", "{}")));

        AskAnswer result = service(new AskProperties(3, null, null), echo).ask("Never finish");

        assertThat(result.status()).isEqualTo(AskAnswer.Status.STEP_LIMIT_REACHED);
        assertThat(result.answered()).isFalse();
        assertThat(result.answer()).isNull();
        assertThat(result.error()).contains("3 model calls");
        assertThat(result.modelCalls()).isEqualTo(3);
        assertThat(result.steps()).hasSize(3);
        assertThat(chatClient.requests).hasSize(3);
        assertThat(echo.invocations).hasSize(3);
    }

    @Test
    void returnsUnknownToolsAsErrorsTheModelCanReadWithoutRunningAnything() {
        chatClient.enqueue(calling(new ToolCall("c1", "drop_tables", "{}")), answer("I cannot do that."));

        AskAnswer result = service(defaults(), echo).ask("Drop everything");

        assertThat(result.answered()).isTrue();
        AgentStep step = result.steps().getFirst();
        assertThat(step.success()).isFalse();
        assertThat(step.result()).contains("Unknown tool drop_tables").contains("echo");
        assertThat(chatClient.requests.get(1).get(3).content()).startsWith("ERROR: Unknown tool drop_tables");
        assertThat(echo.invocations).isEmpty();
    }

    static Stream<Arguments> invalidArguments() {
        return Stream.of(
                Arguments.of("{not json", "not valid JSON"),
                Arguments.of("[1, 2]", "JSON object"),
                Arguments.of("\"text\"", "JSON object"),
                Arguments.of("42", "JSON object"));
    }

    @ParameterizedTest
    @MethodSource("invalidArguments")
    void rejectsToolArgumentsThatAreNotAJsonObject(String arguments, String expectedMessage) {
        chatClient.enqueue(calling(new ToolCall("c1", "echo", arguments)), answer("done"));

        AskAnswer result = service(defaults(), echo).ask("Go");

        AgentStep step = result.steps().getFirst();
        assertThat(step.success()).isFalse();
        assertThat(step.result()).contains(expectedMessage);
        assertThat(echo.invocations).isEmpty();
        assertThat(result.answered()).isTrue();
    }

    @Test
    void keepsGoingWhenAToolFailsAndDoesNotLeakItsMessage() {
        FakeTool broken = new FakeTool("echo", arguments -> {
            throw new IllegalStateException("boom: jdbc:h2:mem:secret-internals");
        });
        chatClient.enqueue(calling(new ToolCall("c1", "echo", "{}")), answer("The lookup failed."));

        AskAnswer result = service(defaults(), broken).ask("Go");

        assertThat(result.answered()).isTrue();
        AgentStep step = result.steps().getFirst();
        assertThat(step.success()).isFalse();
        assertThat(step.result()).isEqualTo("The tool failed unexpectedly.");
        assertThat(chatClient.requests.get(1).get(3).content())
                .isEqualTo("ERROR: The tool failed unexpectedly.")
                .doesNotContain("boom");
    }

    @Test
    void runsOnlyTheAllowedNumberOfToolCallsPerStep() {
        chatClient.enqueue(
                calling(new ToolCall("a", "echo", "{}"), new ToolCall("b", "echo", "{}")),
                answer("done"));

        AskAnswer result = service(new AskProperties(null, 1, null), echo).ask("Go");

        assertThat(echo.invocations).hasSize(1);
        assertThat(result.steps()).extracting(AgentStep::success).containsExactly(true, false);
        assertThat(result.steps().get(1).result()).contains("Too many tool calls").contains("1");
        List<ChatMessage> second = chatClient.requests.get(1);
        assertThat(second.get(4).toolCallId()).isEqualTo("b");
        assertThat(second.get(4).content()).startsWith("ERROR: Too many tool calls");
    }

    @Test
    void returnsFailedWithTheTraceSoFarWhenALaterModelCallFails() {
        chatClient.enqueue(calling(new ToolCall("c1", "echo", "{}")),
                new InsightException("DIAL returned HTTP 503"));

        AskAnswer result = service(defaults(), echo).ask("Go");

        assertThat(result.status()).isEqualTo(AskAnswer.Status.FAILED);
        assertThat(result.error()).isEqualTo("DIAL returned HTTP 503");
        assertThat(result.answer()).isNull();
        assertThat(result.modelCalls()).isEqualTo(2);
        assertThat(result.steps()).hasSize(1);
    }

    @Test
    void treatsAnEmptyReplyAsAnEmptyAnswer() {
        chatClient.enqueue(new ChatCompletion(null, "gpt-test", USAGE, 0));

        AskAnswer result = service(defaults(), echo).ask("Go");

        assertThat(result.status()).isEqualTo(AskAnswer.Status.ANSWERED);
        assertThat(result.answer()).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("blankQuestions")
    void rejectsBlankQuestionsWithoutCallingTheModel(String question) {
        assertThatThrownBy(() -> service(defaults(), echo).ask(question))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Enter a question.");
        assertThat(chatClient.requests).isEmpty();
    }

    static Stream<String> blankQuestions() {
        return Stream.of(null, "", "   ", "\n\t");
    }

    @Test
    void rejectsQuestionsOverTheLengthLimitWithoutCallingTheModel() {
        String tooLong = "x".repeat(501);

        assertThatThrownBy(() -> service(defaults(), echo).ask(tooLong))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("500");
        assertThat(chatClient.requests).isEmpty();
    }

    @Test
    void acceptsAQuestionExactlyAtTheLengthLimit() {
        chatClient.enqueue(answer("ok"));

        AskAnswer result = service(defaults(), echo).ask("x".repeat(500));

        assertThat(result.answered()).isTrue();
    }

    @Test
    void isUnavailableWithoutAModel() {
        lenient().when(chatClientProvider.getIfAvailable()).thenReturn(null);
        AskService service = service(defaults(), echo);

        assertThat(service.isAvailable()).isFalse();
        assertThatThrownBy(() -> service.ask("Anything"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("INSIGHT_AI_PROVIDER=dial");
    }

    @Test
    void reportsTheQuestionLimitForTheForm() {
        assertThat(service(new AskProperties(null, null, 200), echo).maxQuestionLength()).isEqualTo(200);
    }

    @Test
    void rejectsNonPositiveLimits() {
        assertThatThrownBy(() -> new AskProperties(0, null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AskProperties(null, 0, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AskProperties(null, null, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    private AskService service(AskProperties properties, AgentTool... tools) {
        return new AskService(chatClientProvider, List.of(tools), new SensitiveDataMasker(), new ObjectMapper(),
                properties);
    }

    private static AskProperties defaults() {
        return new AskProperties(null, null, null);
    }

    private static ChatCompletion answer(String text) {
        return new ChatCompletion(text, "gpt-test", USAGE, 0);
    }

    private static ChatCompletion calling(ToolCall... calls) {
        return new ChatCompletion(null, "gpt-test", USAGE, 0, List.of(calls));
    }

    /** Replays prepared replies in order; an element that is an exception is thrown instead of returned. */
    private static final class ScriptedChatClient implements ChatClient {

        private final Deque<Object> script = new ArrayDeque<>();
        private final List<List<ChatMessage>> requests = new ArrayList<>();
        private final List<ChatOptions> options = new ArrayList<>();
        private ChatCompletion repeating;

        void enqueue(Object... replies) {
            script.addAll(List.of(replies));
        }

        /** Answers with this reply whenever the script is used up. */
        void repeat(ChatCompletion reply) {
            this.repeating = reply;
        }

        @Override
        public ChatCompletion complete(List<ChatMessage> messages, ChatOptions options) {
            // The service reuses one list across calls, so keep a copy of what was sent this time
            requests.add(List.copyOf(messages));
            this.options.add(options);
            Object next = script.poll();
            if (next == null) {
                if (repeating != null) {
                    return repeating;
                }
                throw new AssertionError("Unexpected model call number " + requests.size());
            }
            if (next instanceof RuntimeException exception) {
                throw exception;
            }
            return (ChatCompletion) next;
        }
    }

    private static final class FakeTool implements AgentTool {

        private final String name;
        private final Function<JsonNode, ToolResult> handler;
        private final List<JsonNode> invocations = new ArrayList<>();

        private FakeTool(String name, Function<JsonNode, ToolResult> handler) {
            this.name = name;
            this.handler = handler;
        }

        @Override
        public ToolDefinition definition() {
            return new ToolDefinition(name, "Test tool", JsonNodeFactory.instance.objectNode());
        }

        @Override
        public ToolResult execute(JsonNode arguments) {
            invocations.add(arguments);
            return handler.apply(arguments);
        }
    }
}
