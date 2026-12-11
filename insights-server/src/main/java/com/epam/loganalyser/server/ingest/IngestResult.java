package com.epam.loganalyser.server.ingest;

public record IngestResult(String fingerprint, boolean newGroup) {
}
