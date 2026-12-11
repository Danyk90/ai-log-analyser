package com.epam.loganalyser.lib;

/**
 * Delivers a captured error to the insights server.
 */
public interface InsightSender {

    void send(ErrorEventPayload payload) throws Exception;
}
