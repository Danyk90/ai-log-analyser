package com.epam.loganalyser.server.ask;

import com.epam.loganalyser.server.ai.ChatClient;
import com.epam.loganalyser.server.ai.ChatCompletion;
import com.epam.loganalyser.server.ai.ChatMessage;
import com.epam.loganalyser.server.ai.ChatOptions;
import com.epam.loganalyser.server.ai.InsightException;
import com.epam.loganalyser.server.ai.ToolCall;
import com.epam.loganalyser.server.ask.tools.AgentTool;
import com.epam.loganalyser.server.ask.tools.ToolResult;
import com.epam.loganalyser.server.domain.LlmPurpose;
import com.epam.loganalyser.server.guard.masking.MaskedText;
import com.epam.loganalyser.server.guard.masking.SensitiveDataMasker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ask your errors: an agent loop in which the model calls read-only tools until it can answer.
 *
 * <p>Each step is one model call. If the reply asks for tools, they run, their masked results are added to the
 * conversation and the model is called again; a reply without tool calls is the answer. The loop stops after
 * {@link AskProperties#maxSteps()} calls, so a confused model cannot run up cost. Every tool call is kept in the
 * trace that the Ask page shows.
 */
@Service
public class AskService {

    private static final Logger log = LoggerFactory.getLogger(AskService.class);

    private final ObjectProvider<ChatClient> chatClient;
    private final Map<String, AgentTool> tools;
    private final SensitiveDataMasker masker;
    private final ObjectMapper objectMapper;
    private final AskProperties properties;

    public AskService(ObjectProvider<ChatClient> chatClient, List<AgentTool> tools, SensitiveDataMasker masker,
                      ObjectMapper objectMapper, AskProperties properties) {
        this.chatClient = chatClient;
        this.tools = new LinkedHashMap<>();
        tools.forEach(tool -> this.tools.put(tool.name(), tool));
        this.masker = masker;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    /** {@code false} in stub mode: the agent needs a real model that can call tools. */
    public boolean isAvailable() {
        return chatClient.getIfAvailable() != null;
    }

    public int maxQuestionLength() {
        return properties.maxQuestionLength();
    }

    /**
     * @throws IllegalArgumentException if the question is blank or too long
     * @throws IllegalStateException    if no model is configured; check {@link #isAvailable()} first
     */
    public AskAnswer ask(String question) {
        String trimmed = question == null ? "" : question.strip();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Enter a question.");
        }
        if (trimmed.length() > properties.maxQuestionLength()) {
            throw new IllegalArgumentException("Questions can be at most " + properties.maxQuestionLength()
                    + " characters.");
        }
        ChatClient client = chatClient.getIfAvailable();
        if (client == null) {
            throw new IllegalStateException("Ask your errors needs INSIGHT_AI_PROVIDER=dial");
        }

        ChatOptions options = new ChatOptions(LlmPurpose.ASK, null, AskPrompt.VERSION, null,
                tools.values().stream().map(AgentTool::definition).toList());
        List<ChatMessage> messages = new ArrayList<>(List.of(ChatMessage.system(AskPrompt.SYSTEM),
                ChatMessage.user(trimmed)));
        List<AgentStep> steps = new ArrayList<>();
        int maskedValues = 0;

        for (int modelCall = 1; modelCall <= properties.maxSteps(); modelCall++) {
            ChatCompletion completion;
            try {
                completion = client.complete(messages, options);
            } catch (InsightException e) {
                log.warn("Ask model call {} failed: {}", modelCall, e.getMessage());
                return new AskAnswer(trimmed, AskAnswer.Status.FAILED, null, e.getMessage(), steps, modelCall,
                        maskedValues);
            }
            if (!completion.hasToolCalls()) {
                String answer = completion.content() == null ? "" : completion.content().strip();
                return new AskAnswer(trimmed, AskAnswer.Status.ANSWERED, answer, null, steps, modelCall,
                        maskedValues);
            }

            messages.add(ChatMessage.assistant(completion.content(), completion.toolCalls()));
            for (int i = 0; i < completion.toolCalls().size(); i++) {
                ToolCall call = completion.toolCalls().get(i);
                StepOutcome outcome = i < properties.maxToolCallsPerStep()
                        ? run(call)
                        : new StepOutcome(call.arguments(), ToolResult.failure("Too many tool calls in one step; "
                        + "at most " + properties.maxToolCallsPerStep() + " run per step."));
                // Rows can contain log text, so results are masked before the model sees them. Masking here,
                // once, keeps the count right: the chat client re-masks the whole conversation on every call.
                MaskedText masked = masker.mask(outcome.result().content());
                maskedValues += masked.replacements();
                messages.add(ChatMessage.toolResult(call.id(), masked.text()));
                steps.add(new AgentStep(steps.size() + 1, modelCall, call.name(), outcome.input(),
                        outcome.result().summary(), outcome.result().success()));
            }
        }
        return new AskAnswer(trimmed, AskAnswer.Status.STEP_LIMIT_REACHED, null,
                "Stopped after " + properties.maxSteps() + " model calls without a final answer. "
                        + "Try a more specific question.", steps, properties.maxSteps(), maskedValues);
    }

    private StepOutcome run(ToolCall call) {
        AgentTool tool = tools.get(call.name());
        if (tool == null) {
            return new StepOutcome(call.arguments(), ToolResult.failure("Unknown tool " + call.name()
                    + ". Available tools: " + String.join(", ", tools.keySet()) + "."));
        }
        JsonNode arguments;
        try {
            arguments = objectMapper.readTree(call.arguments());
        } catch (JsonProcessingException e) {
            return new StepOutcome(call.arguments(), ToolResult.failure("The arguments are not valid JSON."));
        }
        if (arguments == null || !arguments.isObject()) {
            return new StepOutcome(call.arguments(), ToolResult.failure("The arguments must be a JSON object."));
        }
        String input = tool.describeInput(arguments);
        try {
            return new StepOutcome(input, tool.execute(arguments));
        } catch (RuntimeException e) {
            // A tool bug must not end the conversation or leak internals to the model
            log.warn("Tool {} failed for arguments {}", call.name(), call.arguments(), e);
            return new StepOutcome(input, ToolResult.failure("The tool failed unexpectedly."));
        }
    }

    private record StepOutcome(String input, ToolResult result) {
    }
}
