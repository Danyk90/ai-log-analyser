package com.epam.loganalyser.server.guard.sql;

import java.util.List;
import java.util.Map;

/**
 * Rows returned by a read-only query.
 *
 * @param columns   column labels in select order
 * @param rows      one map per row, keyed by column label, in column order
 * @param truncated {@code true} if the query had more rows than the row limit
 */
public record QueryResult(List<String> columns, List<Map<String, Object>> rows, boolean truncated) {

    public QueryResult {
        columns = List.copyOf(columns);
        rows = List.copyOf(rows);
    }
}
