package com.epam.loganalyser.server.ask.tools;

import com.epam.loganalyser.server.domain.Severity;
import com.epam.loganalyser.server.guard.sql.QueryResult;
import com.epam.loganalyser.server.guard.sql.ReadOnlySqlExecutor;
import com.epam.loganalyser.server.guard.sql.SqlExecutionException;
import com.epam.loganalyser.server.guard.sql.SqlRejectedException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RunReadOnlySqlToolTest {

    private static final String SQL = "SELECT fingerprint, occurrences FROM error_group";

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private ReadOnlySqlExecutor executor;

    private RunReadOnlySqlTool tool;

    @BeforeEach
    void setUp() {
        tool = new RunReadOnlySqlTool(executor, objectMapper);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"other\":\"x\"}", "{\"sql\":null}", "{\"sql\":\"   \"}", "{\"sql\":42}"})
    void requiresASqlArgument(String arguments) throws Exception {
        ToolResult result = tool.execute(objectMapper.readTree(arguments));

        assertThat(result.success()).isFalse();
        assertThat(result.content()).startsWith("ERROR:").contains("'sql'");
        assertThat(result.summary()).contains("sql");
        verifyNoInteractions(executor);
    }

    @Test
    void returnsColumnsRowsAndCountsAsJson() throws Exception {
        when(executor.execute(SQL)).thenReturn(new QueryResult(List.of("fingerprint", "occurrences"),
                List.of(Map.of("fingerprint", "aaaa", "occurrences", 3), Map.of("fingerprint", "bbbb", "occurrences", 1)),
                false));

        ToolResult result = tool.execute(arguments(SQL));

        assertThat(result.success()).isTrue();
        JsonNode content = objectMapper.readTree(result.content());
        assertThat(content.path("columns")).extracting(JsonNode::asText).containsExactly("fingerprint", "occurrences");
        assertThat(content.path("rows")).hasSize(2);
        assertThat(content.path("rows").get(0).path("fingerprint").asText()).isEqualTo("aaaa");
        assertThat(content.path("rows").get(0).path("occurrences").asInt()).isEqualTo(3);
        assertThat(content.path("rowCount").asInt()).isEqualTo(2);
        assertThat(content.path("truncated").asBoolean()).isFalse();
        assertThat(result.content()).doesNotContain("result cut");
    }

    @Test
    void passesTheStrippedSqlToTheExecutor() {
        when(executor.execute(SQL)).thenReturn(new QueryResult(List.of("n"), List.of(), false));

        ToolResult result = tool.execute(arguments("  " + SQL + "\n"));

        assertThat(result.success()).isTrue();
    }

    @Test
    void summaryCountsManyRows() {
        when(executor.execute(SQL)).thenReturn(new QueryResult(List.of("n"),
                List.of(Map.of("n", 1), Map.of("n", 2), Map.of("n", 3)), false));

        assertThat(tool.execute(arguments(SQL)).summary()).isEqualTo("3 rows");
    }

    @Test
    void summaryUsesSingularForOneRow() {
        when(executor.execute(SQL)).thenReturn(new QueryResult(List.of("n"), List.of(Map.of("n", 1)), false));

        assertThat(tool.execute(arguments(SQL)).summary()).isEqualTo("1 row");
    }

    @Test
    void summaryCountsZeroRows() throws Exception {
        when(executor.execute(SQL)).thenReturn(new QueryResult(List.of("n"), List.of(), false));

        ToolResult result = tool.execute(arguments(SQL));

        assertThat(result.summary()).isEqualTo("0 rows");
        assertThat(objectMapper.readTree(result.content()).path("rows")).isEmpty();
    }

    @Test
    void summaryMentionsTheRowLimitWhenTruncated() throws Exception {
        when(executor.execute(SQL)).thenReturn(new QueryResult(List.of("n"),
                List.of(Map.of("n", 1), Map.of("n", 2)), true));

        ToolResult result = tool.execute(arguments(SQL));

        assertThat(result.success()).isTrue();
        assertThat(result.summary()).isEqualTo("2 rows (cut at the row limit)");
        assertThat(objectMapper.readTree(result.content()).path("truncated").asBoolean()).isTrue();
    }

    @Test
    void returnsRejectedQueriesAsToolErrors() {
        when(executor.execute("DELETE FROM error_group"))
                .thenThrow(new SqlRejectedException("Only SELECT statements are allowed."));

        ToolResult result = tool.execute(arguments("DELETE FROM error_group"));

        assertThat(result.success()).isFalse();
        assertThat(result.content()).startsWith("ERROR: Query rejected:")
                .contains("Only SELECT statements are allowed.");
        assertThat(result.summary()).isEqualTo("Query rejected: Only SELECT statements are allowed.");
    }

    @Test
    void returnsExecutionFailuresAsToolErrors() {
        when(executor.execute(SQL)).thenThrow(new SqlExecutionException("The query failed: Column \"X\" not found",
                new RuntimeException("boom")));

        ToolResult result = tool.execute(arguments(SQL));

        assertThat(result.success()).isFalse();
        assertThat(result.content()).isEqualTo("ERROR: The query failed: Column \"X\" not found");
        assertThat(result.content()).doesNotContain("Query rejected");
    }

    @Test
    void describesTheInputAsTheSqlText() {
        assertThat(tool.describeInput(arguments("  " + SQL + " "))).isEqualTo(SQL);
    }

    @Test
    void describesInputWithoutSqlAsTheRawArguments() throws Exception {
        JsonNode arguments = objectMapper.readTree("{\"other\":1}");

        assertThat(tool.describeInput(arguments)).isEqualTo("{\"other\":1}");
    }

    @Test
    void rendersTimesAndEnumsAsStrings() throws Exception {
        LocalDateTime time = LocalDateTime.of(2026, 12, 11, 9, 0, 30);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("seen", Timestamp.valueOf(time));
        row.put("created", time);
        row.put("severity", Severity.HIGH);
        row.put("count", 7);
        row.put("nothing", null);
        when(executor.execute(SQL)).thenReturn(new QueryResult(
                List.of("seen", "created", "severity", "count", "nothing"), List.of(row), false));

        JsonNode first = objectMapper.readTree(tool.execute(arguments(SQL)).content()).path("rows").get(0);

        assertThat(first.path("seen").asText()).isEqualTo("2026-12-11T09:00:30");
        assertThat(first.path("created").asText()).isEqualTo("2026-12-11T09:00:30");
        assertThat(first.path("severity").asText()).isEqualTo("HIGH");
        assertThat(first.path("count").isNumber()).isTrue();
        assertThat(first.path("nothing").isNull()).isTrue();
    }

    @Test
    void shortensValuesLongerThanTheValueLimit() throws Exception {
        String atLimit = "a".repeat(ToolJson.MAX_VALUE_LENGTH);
        String overLimit = "b".repeat(ToolJson.MAX_VALUE_LENGTH + 500);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("short", atLimit);
        row.put("long", overLimit);
        when(executor.execute(SQL)).thenReturn(new QueryResult(List.of("short", "long"), List.of(row), false));

        JsonNode first = objectMapper.readTree(tool.execute(arguments(SQL)).content()).path("rows").get(0);

        assertThat(first.path("short").asText()).isEqualTo(atLimit);
        assertThat(first.path("long").asText()).isEqualTo("b".repeat(ToolJson.MAX_VALUE_LENGTH) + "...");
    }

    @Test
    void cutsTheWholeResultAtTheResultLimit() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            rows.add(Map.of("text", "y".repeat(ToolJson.MAX_VALUE_LENGTH)));
        }
        when(executor.execute(SQL)).thenReturn(new QueryResult(List.of("text"), rows, false));

        ToolResult result = tool.execute(arguments(SQL));

        assertThat(result.success()).isTrue();
        assertThat(result.summary()).isEqualTo("30 rows");
        assertThat(result.content().indexOf("... [result cut")).isEqualTo(ToolJson.MAX_RESULT_LENGTH);
        assertThat(result.content()).contains("result cut at " + ToolJson.MAX_RESULT_LENGTH + " characters");
        assertThat(result.content()).endsWith("ask for fewer rows or columns]");
    }

    private JsonNode arguments(String sql) {
        return objectMapper.createObjectNode().put("sql", sql);
    }
}
