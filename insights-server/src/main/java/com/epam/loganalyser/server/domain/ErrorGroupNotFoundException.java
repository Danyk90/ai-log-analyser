package com.epam.loganalyser.server.domain;

/**
 * Thrown when no error group exists for a fingerprint.
 */
public class ErrorGroupNotFoundException extends RuntimeException {

    private final String fingerprint;

    public ErrorGroupNotFoundException(String fingerprint) {
        super("Unknown error group " + fingerprint);
        this.fingerprint = fingerprint;
    }

    public String getFingerprint() {
        return fingerprint;
    }
}
