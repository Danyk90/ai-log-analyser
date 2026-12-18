package com.epam.loganalyser.server.guard.sql;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs against a real in-memory H2 database, because the point is what the database itself refuses.
 */
class ReadOnlySqlExecutorTest {

    private static final List<String> ALLOWED_TABLES = List.of("error_group", "error_event", "ai_insight");

    private JdbcTemplate admin;
    private JdbcDataSource readerDataSource;
    private SqlGuardProperties properties;

    @BeforeEach
    void setUp() {
        String url = "jdbc:h2:mem:reader-test-" + UUID.randomUUID();
        admin = new JdbcTemplate(dataSource(url + ";DB_CLOSE_DELAY=-1", "sa", ""));
        admin.execute("CREATE TABLE error_group (fingerprint VARCHAR(64) PRIMARY KEY, occurrences INTEGER)");
        admin.execute("CREATE TABLE error_event (id INTEGER PRIMARY KEY, fingerprint VARCHAR(64))");
        admin.execute("CREATE TABLE ai_insight (id INTEGER PRIMARY KEY, fingerprint VARCHAR(64))");
        admin.execute("CREATE TABLE llm_call (id INTEGER PRIMARY KEY, model VARCHAR(100))");
        for (int i = 1; i <= 5; i++) {
            admin.update("INSERT INTO error_group VALUES (?, ?)", "fp-" + i, i);
        }
        admin.update("INSERT INTO llm_call VALUES (1, 'gpt-test')");

        ReaderAccount account = new ReaderAccount("insight_reader", "reader-pass'word");
        new ReaderAccountProvisioner(admin).provision(account, ALLOWED_TABLES);
        readerDataSource = dataSource(url, account.username(), account.password());
        properties = new SqlGuardProperties(ALLOWED_TABLES, 3, Duration.ofSeconds(5), null, null, null, null);
    }

    @Test
    void returnsColumnsAndRowsOfAGuardedQuery() {
        ReadOnlySqlExecutor executor = executor(new SqlGuard(properties));

        QueryResult result = executor.execute(
                "SELECT fingerprint, occurrences FROM error_group WHERE occurrences <= 2 ORDER BY occurrences");

        assertThat(result.columns()).containsExactly("FINGERPRINT", "OCCURRENCES");
        assertThat(result.rows()).hasSize(2);
        assertThat(result.rows().getFirst()).containsEntry("FINGERPRINT", "fp-1").containsEntry("OCCURRENCES", 1);
        assertThat(result.truncated()).isFalse();
    }

    @Test
    void runsAQueryThatEndsWithASemicolonOnTheFirstTry() {
        QueryResult result = executor(new SqlGuard(properties))
                .execute("SELECT fingerprint FROM error_group WHERE occurrences <= 2 ORDER BY occurrences;");

        assertThat(result.rows()).hasSize(2);
        assertThat(result.rows().getFirst()).containsEntry("FINGERPRINT", "fp-1");
    }

    @Test
    void stillRefusesASecondStatementAfterTheSemicolon() {
        assertThatThrownBy(() -> executor(new SqlGuard(properties))
                .execute("SELECT * FROM error_group; DELETE FROM error_group;"))
                .isInstanceOf(SqlRejectedException.class);
        assertThat(admin.queryForObject("SELECT COUNT(*) FROM error_group", Integer.class)).isEqualTo(5);
    }

    @Test
    void cutsOffAtTheRowLimitAndSaysSo() {
        QueryResult result = executor(new SqlGuard(properties)).execute("SELECT * FROM error_group");

        assertThat(result.rows()).hasSize(3);
        assertThat(result.truncated()).isTrue();
    }

    @Test
    void exactlyMaxRowsIsNotTruncated() {
        QueryResult result = executor(new SqlGuard(properties))
                .execute("SELECT * FROM error_group WHERE occurrences <= 3");

        assertThat(result.rows()).hasSize(3);
        assertThat(result.truncated()).isFalse();
    }

    @Test
    void guardRejectsBeforeTheDatabaseIsReached() {
        assertThatThrownBy(() -> executor(new SqlGuard(properties)).execute("DELETE FROM error_group"))
                .isInstanceOf(SqlRejectedException.class);
        assertThat(admin.queryForObject("SELECT COUNT(*) FROM error_group", Integer.class)).isEqualTo(5);
    }

    @Test
    void databaseRefusesWritesEvenIfTheGuardIsBypassed() {
        ReadOnlySqlExecutor executor = executor(permissiveGuard());

        assertThatThrownBy(() -> executor.execute("DELETE FROM error_group"))
                .isInstanceOf(SqlExecutionException.class);
        assertThatThrownBy(() -> executor.execute("INSERT INTO error_group VALUES ('fp-x', 1)"))
                .isInstanceOf(SqlExecutionException.class);
        assertThat(admin.queryForObject("SELECT COUNT(*) FROM error_group", Integer.class)).isEqualTo(5);
    }

    @Test
    void readerUserHasNoWriteRights() {
        JdbcTemplate reader = new JdbcTemplate(readerDataSource);

        assertThatThrownBy(() -> reader.update("DELETE FROM error_group"))
                .hasMessageContaining("Not enough rights");
        assertThatThrownBy(() -> reader.update("INSERT INTO error_group VALUES ('fp-x', 1)"))
                .hasMessageContaining("Not enough rights");
        assertThatThrownBy(() -> reader.execute("DROP TABLE error_group"))
                .hasMessageContaining("Not enough rights");
        assertThat(admin.queryForObject("SELECT COUNT(*) FROM error_group", Integer.class)).isEqualTo(5);
    }

    @Test
    void databaseRefusesTablesOutsideTheGrantEvenIfTheGuardIsBypassed() {
        assertThatThrownBy(() -> executor(permissiveGuard()).execute("SELECT * FROM llm_call"))
                .isInstanceOf(SqlExecutionException.class)
                .hasMessageContaining("The query failed");
    }

    @Test
    void reportsDatabaseErrorsAsExecutionFailures() {
        assertThatThrownBy(() -> executor(new SqlGuard(properties)).execute("SELECT no_such_column FROM error_group"))
                .isInstanceOf(SqlExecutionException.class)
                .hasMessageContaining("NO_SUCH_COLUMN");
    }

    @Test
    void provisioningIsIdempotent() {
        ReaderAccount account = new ReaderAccount("insight_reader", "new-password");
        new ReaderAccountProvisioner(admin).provision(account, ALLOWED_TABLES);

        readerDataSource = dataSource(readerDataSource.getURL(), account.username(), account.password());
        assertThat(executor(new SqlGuard(properties)).execute("SELECT * FROM ai_insight").rows()).isEmpty();
    }

    private ReadOnlySqlExecutor executor(SqlGuard guard) {
        return new ReadOnlySqlExecutor(guard, readerDataSource, properties);
    }

    /** Stands in for a guard with a bug that lets everything through. */
    private SqlGuard permissiveGuard() {
        return new SqlGuard(properties) {
            @Override
            public ValidatedQuery check(String sql) {
                return new ValidatedQuery(sql, java.util.Set.of());
            }
        };
    }

    private static JdbcDataSource dataSource(String url, String user, String password) {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL(url);
        dataSource.setUser(user);
        dataSource.setPassword(password);
        return dataSource;
    }
}
