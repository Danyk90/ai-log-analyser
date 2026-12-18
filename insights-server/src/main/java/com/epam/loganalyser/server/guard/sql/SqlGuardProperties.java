package com.epam.loganalyser.server.guard.sql;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Limits for model-generated SQL.
 *
 * @param allowedTables   the only tables a query may read
 * @param maxRows         rows returned at most; more rows are cut off and flagged
 * @param queryTimeout    how long a query may run
 * @param maxLength       longest accepted query, in characters
 * @param readerUsername  database user that runs the queries; it can only read {@code allowedTables}
 * @param readerPassword  its password; blank generates a random one at startup, which is enough for in-memory H2
 * @param provisionReader create the reader user and its grants at startup (H2 syntax); turn off where a DBA
 *                        provisions the user
 */
@ConfigurationProperties(prefix = "insight.guard.sql")
public record SqlGuardProperties(
        List<String> allowedTables,
        Integer maxRows,
        Duration queryTimeout,
        Integer maxLength,
        String readerUsername,
        String readerPassword,
        Boolean provisionReader) {

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,62}");

    public SqlGuardProperties {
        if (allowedTables == null || allowedTables.isEmpty()) {
            allowedTables = List.of("error_group", "error_event", "ai_insight");
        }
        allowedTables = allowedTables.stream().map(table -> requireIdentifier(table, "allowed-tables")).toList();
        if (maxRows == null) {
            maxRows = 100;
        }
        if (queryTimeout == null) {
            queryTimeout = Duration.ofSeconds(5);
        }
        if (maxLength == null) {
            maxLength = 4000;
        }
        if (readerUsername == null || readerUsername.isBlank()) {
            readerUsername = "insight_reader";
        }
        requireIdentifier(readerUsername, "reader-username");
        if (provisionReader == null) {
            provisionReader = true;
        }
        if (maxRows <= 0 || maxLength <= 0) {
            throw new IllegalArgumentException("insight.guard.sql.max-rows and max-length must be positive");
        }
        if (queryTimeout.toSeconds() < 1) {
            throw new IllegalArgumentException("insight.guard.sql.query-timeout must be at least 1 second");
        }
    }

    /** Names end up in SQL text, so only plain identifiers are accepted. */
    private static String requireIdentifier(String value, String property) {
        if (value == null || !IDENTIFIER.matcher(value).matches()) {
            throw new IllegalArgumentException("insight.guard.sql." + property + " must be a plain SQL identifier: " + value);
        }
        return value;
    }

    @Override
    public String toString() {
        return "SqlGuardProperties[allowedTables=" + allowedTables + ", maxRows=" + maxRows
                + ", queryTimeout=" + queryTimeout + ", maxLength=" + maxLength + ", readerUsername=" + readerUsername
                + ", readerPassword=****, provisionReader=" + provisionReader + "]";
    }
}
