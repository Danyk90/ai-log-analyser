package com.epam.loganalyser.server.guard.sql;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SqlGuardTest {

    private final SqlGuard guard = new SqlGuard(SqlGuardTestSupport.defaultProperties());

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT * FROM error_group",
            "select fingerprint, occurrences from error_group where status = 'NEW' order by occurrences desc limit 10",
            "SELECT g.exception_class, COUNT(e.id) AS events FROM error_group g JOIN error_event e "
                    + "ON e.fingerprint = g.fingerprint GROUP BY g.exception_class",
            "SELECT * FROM PUBLIC.ERROR_GROUP",
            "SELECT * FROM \"error_group\"",
            "WITH recent AS (SELECT * FROM error_event WHERE occurred_at > CURRENT_DATE) "
                    + "SELECT fingerprint, COUNT(*) FROM recent GROUP BY fingerprint",
            "SELECT i.summary FROM ai_insight i WHERE i.fingerprint IN (SELECT fingerprint FROM error_group)",
            "SELECT fingerprint FROM error_group UNION SELECT fingerprint FROM ai_insight",
            "SELECT LOWER(app_name), MAX(last_seen) FROM error_group GROUP BY LOWER(app_name)",
            "  SELECT 1 FROM error_group  "
    })
    void acceptsReadOnlyQueriesOnAllowedTables(String sql) {
        ValidatedQuery query = guard.check(sql);

        assertThat(query.sql()).isEqualTo(sql.strip());
        assertThat(query.tables()).isNotEmpty().isSubsetOf("error_group", "error_event", "ai_insight");
    }

    @Test
    void reportsTablesWithoutCteNames() {
        ValidatedQuery query = guard.check(
                "WITH recent AS (SELECT * FROM error_event) SELECT * FROM recent JOIN error_group g ON 1 = 1");

        assertThat(query.tables()).containsExactlyInAnyOrder("error_event", "error_group");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '"', value = {
            "DELETE FROM error_group                                       | Only SELECT",
            "DROP TABLE error_group                                        | Only SELECT",
            "UPDATE error_group SET status = 'IGNORED'                     | Only SELECT",
            "INSERT INTO error_group (fingerprint) VALUES ('x')            | Only SELECT",
            "TRUNCATE TABLE ai_insight                                     | Only SELECT",
            "CREATE USER hacker PASSWORD 'x'                               | Only SELECT",
            "SELECT * FROM error_group; DELETE FROM error_group            | semicolon",
            "SELECT * FROM error_group;;                                   | semicolon",
            "SELECT * FROM error_group; ;                                  | semicolon",
            "SELECT ';' FROM error_group                                   | semicolon",
            "SELECT * FROM error_group -- WHERE status = 'NEW'             | Comments",
            "SELECT * FROM error_group /* hidden */                        | Comments",
            "SELECT * FROM llm_call                                        | Not allowed: llm_call",
            "SELECT * FROM error_group JOIN llm_call ON 1 = 1              | Not allowed: llm_call",
            "SELECT * FROM INFORMATION_SCHEMA.USERS                        | Not allowed: information_schema.users",
            "SELECT * FROM other.error_group                               | Not allowed: other.error_group",
            "SELECT * FROM error_embedding                                 | Not allowed: error_embedding",
            "SELECT FILE_READ('/etc/passwd') FROM error_group              | functions are not allowed: file_read",
            "SELECT CSVREAD('/tmp/x.csv') FROM error_group                 | functions are not allowed: csvread",
            "SELECT * FROM error_group FOR UPDATE                          | FOR UPDATE",
            "SELEKT * FROM error_group                                     | could not be parsed",
            "SELECT * FROM (SELECT * FROM llm_call) x                      | Not allowed: llm_call"
    })
    void rejectsUnsafeQueries(String sql, String reason) {
        assertThatThrownBy(() -> guard.check(sql.strip()))
                .isInstanceOf(SqlRejectedException.class)
                .hasMessageContaining(reason.strip());
    }

    @Test
    void removesOneTrailingSemicolonSoTheQueryRunsOnTheFirstTry() {
        assertThat(guard.check("SELECT * FROM error_group;").sql()).isEqualTo("SELECT * FROM error_group");
        assertThat(guard.check("SELECT * FROM error_group ;").sql()).isEqualTo("SELECT * FROM error_group");
        assertThat(guard.check("  SELECT COUNT(*) FROM error_group;\n  ").sql())
                .isEqualTo("SELECT COUNT(*) FROM error_group");
    }

    @Test
    void acceptsTheQueryTheAgentFirstSentWithATrailingSemicolon() {
        ValidatedQuery query = guard.check("SELECT COUNT(*) AS timeout_exceptions_count FROM error_group "
                + "WHERE exception_class LIKE '%Timeout%';");

        assertThat(query.sql()).doesNotEndWith(";");
        assertThat(query.tables()).containsExactly("error_group");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "DELETE FROM error_group;",
            "DROP TABLE error_group;",
            "SELECT * FROM llm_call;",
            "SELECT * FROM error_group FOR UPDATE;"
    })
    void aTrailingSemicolonDoesNotMakeAnUnsafeQuerySafe(String sql) {
        assertThatThrownBy(() -> guard.check(sql)).isInstanceOf(SqlRejectedException.class);
    }

    @Test
    void stripsOnlyASingleTrailingSemicolon() {
        assertThat(SqlGuard.stripTrailingSemicolon("SELECT 1")).isEqualTo("SELECT 1");
        assertThat(SqlGuard.stripTrailingSemicolon("SELECT 1;")).isEqualTo("SELECT 1");
        assertThat(SqlGuard.stripTrailingSemicolon("SELECT 1 ;")).isEqualTo("SELECT 1");
        assertThat(SqlGuard.stripTrailingSemicolon("SELECT 1;;")).isEqualTo("SELECT 1;");
    }

    @Test
    void theRejectionForALaterSemicolonExplainsWhatIsAllowed() {
        assertThatThrownBy(() -> guard.check("SELECT 1 FROM error_group; SELECT 2 FROM error_group"))
                .isInstanceOf(SqlRejectedException.class)
                .hasMessageContaining("A single semicolon at the end is fine");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void rejectsEmptyQueries(String sql) {
        assertThatThrownBy(() -> guard.check(sql))
                .isInstanceOf(SqlRejectedException.class)
                .hasMessageContaining("empty");
    }

    @Test
    void rejectsNull() {
        assertThatThrownBy(() -> guard.check(null)).isInstanceOf(SqlRejectedException.class);
    }

    @Test
    void rejectsQueriesOverTheLengthLimit() {
        String sql = "SELECT * FROM error_group WHERE app_name = '" + "x".repeat(4000) + "'";

        assertThatThrownBy(() -> guard.check(sql))
                .isInstanceOf(SqlRejectedException.class)
                .hasMessageContaining("longer than 4000");
    }

    @Test
    void rejectionMessageListsTheAllowedTablesSoTheModelCanCorrectItself() {
        assertThatThrownBy(() -> guard.check("SELECT * FROM users"))
                .hasMessageContaining("ai_insight, error_event, error_group");
    }

    @ParameterizedTest
    @CsvSource({
            "error_group, error_group",
            "PUBLIC.ERROR_GROUP, error_group",
            "\"PUBLIC\".\"error_group\", error_group",
            "information_schema.users, information_schema.users",
            "db.public.error_group, db.public.error_group"
    })
    void normalizesTableNames(String name, String expected) {
        assertThat(SqlGuard.normalizeTableName(name)).isEqualTo(expected);
    }
}
