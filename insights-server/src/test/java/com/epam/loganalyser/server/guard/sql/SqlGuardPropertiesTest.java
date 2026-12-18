package com.epam.loganalyser.server.guard.sql;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SqlGuardPropertiesTest {

    @Test
    void defaultsMatchThePlan() {
        SqlGuardProperties properties = SqlGuardTestSupport.defaultProperties();

        assertThat(properties.allowedTables()).containsExactly("error_group", "error_event", "ai_insight");
        assertThat(properties.maxRows()).isEqualTo(100);
        assertThat(properties.queryTimeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(properties.readerUsername()).isEqualTo("insight_reader");
        assertThat(properties.provisionReader()).isTrue();
    }

    @Test
    void rejectsTableNamesThatAreNotPlainIdentifiers() {
        assertThatThrownBy(() -> new SqlGuardProperties(List.of("error_group; DROP TABLE x"),
                null, null, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("allowed-tables");
    }

    @Test
    void rejectsUsernameThatIsNotAPlainIdentifier() {
        assertThatThrownBy(() -> new SqlGuardProperties(null, null, null, null, "reader' OR '1", null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("reader-username");
    }

    @Test
    void rejectsNonPositiveLimits() {
        assertThatThrownBy(() -> new SqlGuardProperties(null, 0, null, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SqlGuardProperties(null, null, Duration.ofMillis(10), null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void toStringHidesThePassword() {
        SqlGuardProperties properties = new SqlGuardProperties(null, null, null, null, null, "s3cret", null);

        assertThat(properties.toString()).doesNotContain("s3cret");
        assertThat(new ReaderAccount("insight_reader", "s3cret").toString()).doesNotContain("s3cret");
    }
}
