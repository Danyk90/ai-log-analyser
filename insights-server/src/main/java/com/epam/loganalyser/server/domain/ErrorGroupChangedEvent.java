package com.epam.loganalyser.server.domain;

import java.util.Objects;

/**
 * Published after an error group change is committed, so listeners such as the live dashboard see stored data.
 */
public record ErrorGroupChangedEvent(String fingerprint, Change change) {

    public enum Change {
        /** A new fingerprint was seen and its group created. */
        NEW_GROUP,
        /** Another event was added to an existing group. */
        OCCURRENCE,
        /** An AI insight was stored. */
        ANALYZED,
        /** The AI analysis failed; the group can be retried. */
        ANALYSIS_FAILED
    }

    public ErrorGroupChangedEvent {
        Objects.requireNonNull(fingerprint, "fingerprint");
        Objects.requireNonNull(change, "change");
    }
}
