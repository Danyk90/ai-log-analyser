package com.epam.loganalyser.server.guard.sql;

import java.util.Set;

/**
 * A query that passed {@link SqlGuard}.
 *
 * @param sql    the query, as received apart from surrounding whitespace
 * @param tables the tables it reads, lower case
 */
public record ValidatedQuery(String sql, Set<String> tables) {

    public ValidatedQuery {
        tables = Set.copyOf(tables);
    }
}
