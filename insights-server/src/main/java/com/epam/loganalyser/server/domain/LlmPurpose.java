package com.epam.loganalyser.server.domain;

/**
 * Why a model was called. Stored with every {@link LlmCall}, so usage and cost can be split by feature.
 */
public enum LlmPurpose {
    ANALYSIS,
    EMBEDDING,
    ASK,
    JUDGE,
    CLASSIFY,
    TICKET
}
