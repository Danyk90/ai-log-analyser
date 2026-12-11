package com.epam.loganalyser.server.ingest;

/**
 * Published after a never-seen-before fingerprint has been stored.
 */
public record NewErrorGroupEvent(String fingerprint) {
}
