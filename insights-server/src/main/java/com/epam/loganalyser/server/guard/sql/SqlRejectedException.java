package com.epam.loganalyser.server.guard.sql;

/**
 * Generated SQL failed the guard. The message says why in terms a model can act on, so it can be returned to the
 * model as a tool error and let it correct the query.
 */
public class SqlRejectedException extends RuntimeException {

    public SqlRejectedException(String message) {
        super(message);
    }

    public SqlRejectedException(String message, Throwable cause) {
        super(message, cause);
    }
}
