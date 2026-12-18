package com.epam.loganalyser.server.guard.sql;

/**
 * A query passed the guard but the database could not run it, for example because of a wrong column name,
 * missing rights or the query timeout.
 */
public class SqlExecutionException extends RuntimeException {

    public SqlExecutionException(String message, Throwable cause) {
        super(message, cause);
    }
}
