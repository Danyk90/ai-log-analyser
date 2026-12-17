package com.epam.loganalyser.server.ask.tools;

import com.epam.loganalyser.server.ai.ToolDefinition;
import com.epam.loganalyser.server.guard.sql.QueryResult;
import com.epam.loganalyser.server.guard.sql.ReadOnlySqlExecutor;
import com.epam.loganalyser.server.guard.sql.SqlExecutionException;
import com.epam.loganalyser.server.guard.sql.SqlRejectedException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * {@code run_readonly_sql}: runs one guarded {@code SELECT} as the read-only database user. A rejected or failed
 * query is returned to the model as a tool error, so it can correct the query.
 */
@Component
public class RunReadOnlySqlTool implements AgentTool {

    public static final String NAME = "run_readonly_sql";

    private static final ToolDefinition DEFINITION = new ToolDefinition(NAME,
            "Runs one read-only SQL SELECT (H2 dialect) on the tables error_group, error_event and ai_insight and "
                    + "returns at most 100 rows. No comments and no writes. Do not end the query with a semicolon.",
            ToolParameters.builder()
                    .string("sql", "A single SELECT statement, optionally starting with WITH.", true)
                    .build());

    private final ReadOnlySqlExecutor executor;
    private final ToolJson json;

    public RunReadOnlySqlTool(ReadOnlySqlExecutor executor, ObjectMapper objectMapper) {
        this.executor = executor;
        this.json = new ToolJson(objectMapper);
    }

    @Override
    public ToolDefinition definition() {
        return DEFINITION;
    }

    @Override
    public String describeInput(JsonNode arguments) {
        String sql = ToolJson.text(arguments, "sql");
        return sql == null ? arguments.toString() : sql;
    }

    @Override
    public ToolResult execute(JsonNode arguments) {
        String sql = ToolJson.text(arguments, "sql");
        if (sql == null) {
            return ToolResult.failure("The argument 'sql' is required.");
        }
        QueryResult result;
        try {
            result = executor.execute(sql);
        } catch (SqlRejectedException e) {
            return ToolResult.failure("Query rejected: " + e.getMessage());
        } catch (SqlExecutionException e) {
            return ToolResult.failure(e.getMessage());
        }
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("columns", result.columns());
        output.put("rows", result.rows().stream().map(ToolJson::row).toList());
        output.put("rowCount", result.rows().size());
        output.put("truncated", result.truncated());
        String summary = result.rows().size() + (result.rows().size() == 1 ? " row" : " rows")
                + (result.truncated() ? " (cut at the row limit)" : "");
        return ToolResult.success(json.write(output), summary);
    }
}
