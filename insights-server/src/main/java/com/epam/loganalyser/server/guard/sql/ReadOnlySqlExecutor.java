package com.epam.loganalyser.server.guard.sql;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

import javax.sql.DataSource;
import java.sql.ResultSetMetaData;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs model-generated SQL after {@link SqlGuard} accepts it, on a data source that connects as the read-only
 * reader user, with a row limit and a query timeout. If the guard ever lets a write through, the database
 * still refuses it.
 */
public class ReadOnlySqlExecutor {

    private final SqlGuard guard;
    private final JdbcTemplate readerJdbc;
    private final int maxRows;

    /**
     * @param readerDataSource connects as the reader user; it must not be the application's own data source
     */
    public ReadOnlySqlExecutor(SqlGuard guard, DataSource readerDataSource, SqlGuardProperties properties) {
        this.guard = guard;
        this.maxRows = properties.maxRows();
        this.readerJdbc = new JdbcTemplate(readerDataSource);
        // One extra row tells a full page apart from a cut-off one
        this.readerJdbc.setMaxRows(maxRows + 1);
        this.readerJdbc.setQueryTimeout((int) properties.queryTimeout().toSeconds());
    }

    /**
     * @throws SqlRejectedException  if the guard rejects the query
     * @throws SqlExecutionException if the database cannot run it
     */
    public QueryResult execute(String sql) {
        ValidatedQuery query = guard.check(sql);
        try {
            return readerJdbc.query(query.sql(), extractor());
        } catch (DataAccessException e) {
            throw new SqlExecutionException("The query failed: " + rootMessage(e), e);
        }
    }

    private ResultSetExtractor<QueryResult> extractor() {
        return resultSet -> {
            ResultSetMetaData metaData = resultSet.getMetaData();
            List<String> columns = new ArrayList<>();
            for (int i = 1; i <= metaData.getColumnCount(); i++) {
                columns.add(metaData.getColumnLabel(i));
            }
            List<Map<String, Object>> rows = new ArrayList<>();
            boolean truncated = false;
            while (resultSet.next()) {
                if (rows.size() == maxRows) {
                    truncated = true;
                    break;
                }
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= columns.size(); i++) {
                    row.put(columns.get(i - 1), resultSet.getObject(i));
                }
                rows.add(row);
            }
            return new QueryResult(columns, rows, truncated);
        };
    }

    private static String rootMessage(DataAccessException e) {
        Throwable cause = e.getMostSpecificCause();
        String message = cause.getMessage();
        return message == null ? cause.getClass().getSimpleName() : message.lines().findFirst().orElse(message);
    }
}
