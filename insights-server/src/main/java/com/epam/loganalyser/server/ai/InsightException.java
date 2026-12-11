package com.epam.loganalyser.server.ai;

public class InsightException extends RuntimeException {

    public InsightException(String message) {
        super(message);
    }

    public InsightException(String message, Throwable cause) {
        super(message, cause);
    }
}
