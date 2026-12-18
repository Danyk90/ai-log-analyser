package com.epam.loganalyser.server.eval;

/**
 * The outcome of one automatic check on one case.
 *
 * @param detail what was found, so a failure can be understood from the report alone
 */
public record CheckResult(String name, boolean passed, String detail) {
}
