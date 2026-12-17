package com.epam.loganalyser.server.eval;

import com.epam.loganalyser.server.ai.InsightResult;

import java.util.List;

/**
 * Everything learned about one golden case in one eval run.
 *
 * @param insight the analysis, or {@code null} if it failed
 * @param judge   the judge's rating, or {@code null} if there was no analysis or the judge failed
 * @param note    why the analysis or the judge failed, or {@code null}
 */
public record CaseResult(GoldenCase goldenCase, InsightResult insight, List<CheckResult> checks, JudgeScore judge,
                         String note) {

    public CaseResult {
        checks = List.copyOf(checks);
    }

    public int passedChecks() {
        return (int) checks.stream().filter(CheckResult::passed).count();
    }

    public boolean allPassed() {
        return passedChecks() == checks.size();
    }

    public List<CheckResult> failedChecks() {
        return checks.stream().filter(check -> !check.passed()).toList();
    }
}
