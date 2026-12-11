package com.epam.loganalyser.server.analysis;

/**
 * Result of one AI analysis run.
 */
public enum AnalysisOutcome {

    /** An insight was stored and the group is {@code ANALYZED}. */
    ANALYZED,

    /** The AI call failed; the group is {@code ANALYSIS_FAILED} and can be retried. */
    FAILED
}
