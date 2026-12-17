package com.epam.loganalyser.server.guard.sql;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

/**
 * Creates the read-only database user and grants it {@code SELECT} on the allowed tables only. Uses H2 syntax;
 * on PostgreSQL the user would be provisioned outside the application.
 */
public class ReaderAccountProvisioner {

    private static final Logger log = LoggerFactory.getLogger(ReaderAccountProvisioner.class);

    private final JdbcTemplate adminJdbc;

    public ReaderAccountProvisioner(JdbcTemplate adminJdbc) {
        this.adminJdbc = adminJdbc;
    }

    /**
     * Idempotent: an existing user gets the new password and the same grants.
     *
     * @param tables plain identifiers only; {@link SqlGuardProperties} validates them
     */
    public void provision(ReaderAccount account, List<String> tables) {
        // DDL cannot take bind parameters; the username and tables are validated identifiers
        String password = account.password().replace("'", "''");
        adminJdbc.execute("CREATE USER IF NOT EXISTS " + account.username() + " PASSWORD '" + password + "'");
        adminJdbc.execute("ALTER USER " + account.username() + " SET PASSWORD '" + password + "'");
        adminJdbc.execute("GRANT SELECT ON " + String.join(", ", tables) + " TO " + account.username());
        log.info("Provisioned read-only database user {} with SELECT on {}", account.username(), tables);
    }
}
