package com.epam.loganalyser.server.guard.sql;

/**
 * Shared fixtures for the SQL guardrail tests.
 */
final class SqlGuardTestSupport {

    private SqlGuardTestSupport() {
    }

    /** The defaults from {@link SqlGuardProperties}, as when nothing is configured. */
    static SqlGuardProperties defaultProperties() {
        return new SqlGuardProperties(null, null, null, null, null, null, null);
    }
}
