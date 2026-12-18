package com.epam.loganalyser.server.ask;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Limits for Ask your errors. Each step is one model call, so {@code maxSteps} also bounds the cost of a question.
 *
 * @param maxSteps          model calls per question, at most
 * @param maxToolCallsPerStep tool calls run per model reply; extra calls get an error result
 * @param maxQuestionLength longest accepted question, in characters
 */
@ConfigurationProperties(prefix = "insight.ask")
public record AskProperties(Integer maxSteps, Integer maxToolCallsPerStep, Integer maxQuestionLength) {

    public AskProperties {
        if (maxSteps == null) {
            maxSteps = 5;
        }
        if (maxToolCallsPerStep == null) {
            maxToolCallsPerStep = 4;
        }
        if (maxQuestionLength == null) {
            maxQuestionLength = 500;
        }
        if (maxSteps < 1 || maxToolCallsPerStep < 1 || maxQuestionLength < 1) {
            throw new IllegalArgumentException("insight.ask limits must be positive");
        }
    }
}
