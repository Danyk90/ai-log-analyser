package com.epam.loganalyser.server.ai;

/**
 * Asks an AI model to explain an error.
 */
public interface InsightClient {

    /**
     * @throws InsightException if the model cannot be reached or its reply cannot be used
     */
    InsightResult explain(ErrorContext error);
}
