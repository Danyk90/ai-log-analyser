package com.epam.loganalyser.server.guard.sql;

import java.util.Objects;

/**
 * Credentials of the database user that runs model-generated queries.
 */
public record ReaderAccount(String username, String password) {

    public ReaderAccount {
        Objects.requireNonNull(username, "username");
        Objects.requireNonNull(password, "password");
    }

    @Override
    public String toString() {
        return "ReaderAccount[username=" + username + ", password=****]";
    }
}
