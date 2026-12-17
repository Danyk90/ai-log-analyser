package com.epam.loganalyser.server.ask;

import java.util.List;

/**
 * The outcome of one question, with the full trace of tool calls.
 *
 * @param answer       the model's answer; {@code null} unless {@code status} is {@link Status#ANSWERED}
 * @param error        why there is no answer; {@code null} when answered
 * @param modelCalls   how many model calls were made
 * @param maskedValues how many sensitive values were masked in tool results before they went to the model
 */
public record AskAnswer(
        String question,
        Status status,
        String answer,
        String error,
        List<AgentStep> steps,
        int modelCalls,
        int maskedValues) {

    public enum Status {
        ANSWERED,
        /** The model was still calling tools when the step limit was reached. */
        STEP_LIMIT_REACHED,
        /** A model call failed. */
        FAILED
    }

    public AskAnswer {
        steps = List.copyOf(steps);
    }

    public boolean answered() {
        return status == Status.ANSWERED;
    }
}
