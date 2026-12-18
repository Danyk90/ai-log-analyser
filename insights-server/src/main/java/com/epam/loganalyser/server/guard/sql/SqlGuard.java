package com.epam.loganalyser.server.guard.sql;

import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.Statements;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.util.TablesNamesFinder;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * First line of defence for model-generated SQL: accepts a single read-only query on allowed tables only.
 *
 * <p>Checks, in order: no comments or statement separators; exactly one statement; a {@code SELECT} (optionally
 * with {@code WITH}) without {@code INTO} or {@code FOR UPDATE}; only allowed tables, unqualified or in the
 * {@code public} schema; only allowed functions. The query is parsed with JSqlParser rather than matched with
 * regular expressions.
 *
 * <p>This is not the only defence: {@link ReadOnlySqlExecutor} also runs the query as a database user that can
 * only read the allowed tables, with a row limit and a timeout.
 */
public class SqlGuard {

    /**
     * Functions a query may call: aggregates and common scalar functions. Anything else, such as H2's
     * {@code FILE_READ} or {@code LINK_SCHEMA}, is rejected.
     */
    static final Set<String> ALLOWED_FUNCTIONS = Set.of(
            "count", "sum", "avg", "min", "max",
            "coalesce", "nullif", "greatest", "least",
            "lower", "upper", "length", "char_length", "substring", "substr", "trim", "concat", "replace",
            "left", "right", "position", "locate",
            "abs", "round", "floor", "ceil", "ceiling", "mod",
            "now", "current_date", "current_timestamp", "date_trunc", "datediff", "dateadd",
            "year", "month", "day", "hour", "minute",
            "string_agg", "listagg");

    private final Set<String> allowedTables;
    private final int maxLength;

    public SqlGuard(SqlGuardProperties properties) {
        this.allowedTables = properties.allowedTables().stream()
                .map(table -> table.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
        this.maxLength = properties.maxLength();
    }

    /**
     * @throws SqlRejectedException if the query is not a single read-only query on allowed tables
     */
    public ValidatedQuery check(String sql) {
        if (sql == null || sql.isBlank()) {
            throw new SqlRejectedException("The query is empty.");
        }
        String query = stripTrailingSemicolon(sql.strip());
        if (query.length() > maxLength) {
            throw new SqlRejectedException("The query is longer than " + maxLength + " characters.");
        }
        rejectCommentsAndSeparators(query);

        Select select = parseSingleSelect(query);
        if (select.getForMode() != null || select.getForUpdateTable() != null) {
            throw new SqlRejectedException("Locking clauses such as FOR UPDATE are not allowed.");
        }
        if (select instanceof PlainSelect plain && (plain.getIntoTables() != null || plain.getIntoTempTable() != null)) {
            throw new SqlRejectedException("SELECT ... INTO is not allowed.");
        }

        ReferenceCollector references = new ReferenceCollector();
        Set<String> tables;
        try {
            tables = references.getTables((Statement) select).stream()
                    .map(SqlGuard::normalizeTableName)
                    .collect(Collectors.toCollection(TreeSet::new));
        } catch (UnsupportedOperationException e) {
            throw new SqlRejectedException("The query uses SQL that is not supported here.", e);
        }
        Set<String> unknownTables = new TreeSet<>(tables);
        unknownTables.removeAll(allowedTables);
        if (!unknownTables.isEmpty()) {
            throw new SqlRejectedException("Only these tables can be queried: " + String.join(", ", new TreeSet<>(allowedTables))
                    + ". Not allowed: " + String.join(", ", unknownTables) + ".");
        }
        Set<String> unknownFunctions = new TreeSet<>(references.functions);
        unknownFunctions.removeAll(ALLOWED_FUNCTIONS);
        if (!unknownFunctions.isEmpty()) {
            throw new SqlRejectedException("These functions are not allowed: " + String.join(", ", unknownFunctions) + ".");
        }
        return new ValidatedQuery(query, tables);
    }

    /**
     * Models often end a query with a semicolon. One trailing semicolon is harmless and removed, so the query runs
     * the first time; a semicolon anywhere else is still a second statement and is rejected below.
     */
    static String stripTrailingSemicolon(String query) {
        if (!query.endsWith(";")) {
            return query;
        }
        return query.substring(0, query.length() - 1).stripTrailing();
    }

    /**
     * Comments can hide part of a statement from a reviewer and separators allow a second statement, so both are
     * rejected outright, even inside string literals.
     */
    private static void rejectCommentsAndSeparators(String query) {
        if (query.contains("--") || query.contains("/*") || query.contains("*/") || query.contains("//")) {
            throw new SqlRejectedException("Comments are not allowed in the query.");
        }
        if (query.contains(";")) {
            throw new SqlRejectedException("Only one statement is allowed. A single semicolon at the end is fine; "
                    + "any other semicolon starts a second statement.");
        }
    }

    private static Select parseSingleSelect(String query) {
        Statements statements;
        try {
            statements = CCJSqlParserUtil.parseStatements(query);
        } catch (JSQLParserException e) {
            throw new SqlRejectedException("The query could not be parsed as SQL.", e);
        }
        List<Statement> list = statements == null ? List.of() : statements;
        if (list.size() != 1) {
            throw new SqlRejectedException("Exactly one statement is allowed.");
        }
        if (!(list.getFirst() instanceof Select select)) {
            throw new SqlRejectedException("Only SELECT queries are allowed.");
        }
        return select;
    }

    /**
     * Reduces {@code "PUBLIC"."ERROR_GROUP"} and similar to {@code error_group}. Any other schema or a catalog is
     * kept, so it fails the allowlist; this blocks {@code INFORMATION_SCHEMA} and other system tables.
     */
    static String normalizeTableName(String name) {
        String[] parts = name.split("\\.");
        for (int i = 0; i < parts.length; i++) {
            parts[i] = unquote(parts[i]).toLowerCase(Locale.ROOT);
        }
        if (parts.length == 2 && parts[0].equals("public")) {
            return parts[1];
        }
        return String.join(".", parts);
    }

    private static String unquote(String identifier) {
        String trimmed = identifier.strip();
        if (trimmed.length() >= 2
                && ((trimmed.startsWith("\"") && trimmed.endsWith("\""))
                || (trimmed.startsWith("`") && trimmed.endsWith("`"))
                || (trimmed.startsWith("[") && trimmed.endsWith("]")))) {
            return trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }

    /** Collects table names (without CTE names) and the names of all functions called. */
    private static final class ReferenceCollector extends TablesNamesFinder<Void> {

        private final Set<String> functions = new HashSet<>();

        @Override
        public <S> Void visit(Function function, S context) {
            String name = function.getName();
            if (name != null) {
                String[] parts = name.split("\\.");
                // A schema-qualified function such as PUBLIC.FILE_READ stays qualified and fails the allowlist
                functions.add(parts.length == 1 ? unquote(name).toLowerCase(Locale.ROOT) : name.toLowerCase(Locale.ROOT));
            }
            return super.visit(function, context);
        }
    }
}
