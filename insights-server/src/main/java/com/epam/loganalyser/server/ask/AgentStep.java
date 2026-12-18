package com.epam.loganalyser.server.ask;

/**
 * One tool call in the agent's trace.
 *
 * @param number  1-based position in the trace
 * @param modelCall which model call asked for it, 1-based
 * @param tool    the tool name
 * @param input   what the tool was given; the query itself for SQL
 * @param result  one-line outcome, such as "12 rows" or the reason a query was rejected
 * @param success {@code false} if the call was rejected or failed
 */
public record AgentStep(int number, int modelCall, String tool, String input, String result, boolean success) {
}
