package com.epam.loganalyser.server.config;

import com.epam.loganalyser.server.guard.sql.ReadOnlySqlExecutor;
import com.epam.loganalyser.server.guard.sql.ReaderAccount;
import com.epam.loganalyser.server.guard.sql.ReaderAccountProvisioner;
import com.epam.loganalyser.server.guard.sql.SqlGuard;
import com.epam.loganalyser.server.guard.sql.SqlGuardProperties;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Wires the SQL guardrails: the guard, the read-only reader user and a separate connection pool for it.
 */
@Configuration
@EnableConfigurationProperties(SqlGuardProperties.class)
public class SqlGuardConfig {

    @Bean
    SqlGuard sqlGuard(SqlGuardProperties properties) {
        return new SqlGuard(properties);
    }

    /** Runs after schema.sql, so the grants find their tables. */
    @Bean
    @DependsOnDatabaseInitialization
    ReaderAccount readerAccount(SqlGuardProperties properties, DataSource dataSource) {
        String password = properties.readerPassword() == null || properties.readerPassword().isBlank()
                ? randomPassword()
                : properties.readerPassword();
        ReaderAccount account = new ReaderAccount(properties.readerUsername(), password);
        if (properties.provisionReader()) {
            new ReaderAccountProvisioner(new JdbcTemplate(dataSource)).provision(account, properties.allowedTables());
        }
        return account;
    }

    /**
     * Not a {@link DataSource} bean on purpose: one would replace the application's auto-configured data source.
     */
    @Bean
    ReaderDataSource readerDataSource(DataSourceProperties dataSourceProperties, ReaderAccount account,
                                      SqlGuardProperties properties) {
        HikariConfig config = new HikariConfig();
        // Waiting for a connection counts against the same budget as the query
        config.setConnectionTimeout(Math.max(250, properties.queryTimeout().toMillis()));
        config.setPoolName("insight-reader");
        config.setJdbcUrl(readerUrl(dataSourceProperties.determineUrl()));
        config.setUsername(account.username());
        config.setPassword(account.password());
        config.setReadOnly(true);
        config.setMaximumPoolSize(2);
        config.setMinimumIdle(0);
        // Connect on first use, so startup does not depend on the reader user being reachable
        config.setInitializationFailTimeout(-1);
        return new ReaderDataSource(new HikariDataSource(config));
    }

    @Bean
    ReadOnlySqlExecutor readOnlySqlExecutor(SqlGuard sqlGuard, ReaderDataSource readerDataSource,
                                            SqlGuardProperties properties) {
        return new ReadOnlySqlExecutor(sqlGuard, readerDataSource.dataSource(), properties);
    }

    /**
     * H2 lets only admins pass database settings such as {@code DB_CLOSE_DELAY} in the URL, so the reader connects
     * to the same database without them. The application's own pool keeps the in-memory database open.
     */
    static String readerUrl(String applicationUrl) {
        if (applicationUrl != null && applicationUrl.startsWith("jdbc:h2:") && applicationUrl.contains(";")) {
            return applicationUrl.substring(0, applicationUrl.indexOf(';'));
        }
        return applicationUrl;
    }

    private static String randomPassword() {
        byte[] bytes = new byte[24];
        new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    /** Owns the reader connection pool; Spring closes it on shutdown. */
    public record ReaderDataSource(HikariDataSource dataSource) implements AutoCloseable {

        @Override
        public void close() {
            dataSource.close();
        }
    }
}
