package com.epam.loganalyser.server.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class SqlGuardConfigTest {

    @ParameterizedTest
    @CsvSource({
            "jdbc:h2:mem:loginsight;DB_CLOSE_DELAY=-1, jdbc:h2:mem:loginsight",
            "jdbc:h2:mem:loginsight, jdbc:h2:mem:loginsight",
            "jdbc:h2:file:./data/db;MODE=PostgreSQL;AUTO_SERVER=TRUE, jdbc:h2:file:./data/db",
            "jdbc:postgresql://db:5432/insight?ssl=true;x=y, jdbc:postgresql://db:5432/insight?ssl=true;x=y"
    })
    void readerUrlDropsH2SettingsOnly(String applicationUrl, String expected) {
        assertThat(SqlGuardConfig.readerUrl(applicationUrl)).isEqualTo(expected);
    }

    @Test
    void readerUrlKeepsNull() {
        assertThat(SqlGuardConfig.readerUrl(null)).isNull();
    }
}
