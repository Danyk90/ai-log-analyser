package com.epam.loganalyser.server.eval;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.stream.Collectors;

/**
 * Markdown report of one eval run: totals, one row per case and the details of every case that did not pass.
 * Running the eval before and after a prompt change and comparing two reports gives the accuracy change.
 */
public final class EvalReport {

    private final String model;
    private final String promptVersion;
    private final Instant generatedAt;
    private final List<CaseResult> results;

    public EvalReport(String model, String promptVersion, Instant generatedAt, List<CaseResult> results) {
        this.model = model;
        this.promptVersion = promptVersion;
        this.generatedAt = generatedAt;
        this.results = List.copyOf(results);
    }

    public int caseCount() {
        return results.size();
    }

    public int casesFullyPassed() {
        return (int) results.stream().filter(CaseResult::allPassed).count();
    }

    /** Passed checks over all checks of all cases; a case whose analysis failed counts as one failed check. */
    public double checkPassRate() {
        int total = results.stream().mapToInt(result -> result.checks().size()).sum();
        if (total == 0) {
            return 0;
        }
        return (double) results.stream().mapToInt(CaseResult::passedChecks).sum() / total;
    }

    public OptionalDouble averageCorrectness() {
        return results.stream().map(CaseResult::judge).filter(Objects::nonNull)
                .mapToInt(JudgeScore::correctness).average();
    }

    public OptionalDouble averageUsefulness() {
        return results.stream().map(CaseResult::judge).filter(Objects::nonNull)
                .mapToInt(JudgeScore::usefulness).average();
    }

    /** Passed and total count per check name, in first-seen order. */
    public Map<String, int[]> totalsPerCheck() {
        Map<String, int[]> totals = new LinkedHashMap<>();
        for (CaseResult result : results) {
            for (CheckResult check : result.checks()) {
                int[] counts = totals.computeIfAbsent(check.name(), name -> new int[2]);
                counts[1]++;
                if (check.passed()) {
                    counts[0]++;
                }
            }
        }
        return totals;
    }

    public void write(Path file) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(file, render(), StandardCharsets.UTF_8);
    }

    public String render() {
        StringBuilder out = new StringBuilder();
        out.append("# Eval report\n\n");
        out.append("| | |\n| --- | --- |\n");
        out.append("| Generated | ").append(generatedAt).append(" |\n");
        out.append("| Model | ").append(cell(model)).append(" |\n");
        out.append("| Prompt version | ").append(cell(promptVersion)).append(" |\n");
        out.append("| Judge prompt version | ").append(LlmJudge.PROMPT_VERSION).append(" |\n");
        out.append("| Cases | ").append(caseCount()).append(" |\n\n");

        out.append("## Summary\n\n| Metric | Value |\n| --- | --- |\n");
        out.append("| Cases with every check passed | ").append(casesFullyPassed()).append(" / ").append(caseCount())
                .append(" |\n");
        out.append("| Check pass rate | ").append(percent(checkPassRate())).append(" |\n");
        out.append("| Average correctness (judge) | ").append(score(averageCorrectness())).append(" |\n");
        out.append("| Average usefulness (judge) | ").append(score(averageUsefulness())).append(" |\n\n");

        out.append("## Cases\n\n| Case | Checks | Correctness | Usefulness | Failed checks |\n");
        out.append("| --- | --- | --- | --- | --- |\n");
        for (CaseResult result : results) {
            String failed = result.failedChecks().stream().map(CheckResult::name).collect(Collectors.joining(", "));
            out.append("| ").append(cell(result.goldenCase().id()))
                    .append(" | ").append(result.passedChecks()).append("/").append(result.checks().size())
                    .append(" | ").append(result.judge() == null ? "-" : result.judge().correctness())
                    .append(" | ").append(result.judge() == null ? "-" : result.judge().usefulness())
                    .append(" | ").append(failed.isEmpty() ? "-" : cell(failed))
                    .append(" |\n");
        }

        out.append("\n## Checks\n\n| Check | Passed | Total |\n| --- | --- | --- |\n");
        totalsPerCheck().forEach((name, counts) ->
                out.append("| ").append(cell(name)).append(" | ").append(counts[0]).append(" | ").append(counts[1])
                        .append(" |\n"));

        List<CaseResult> needingAttention = results.stream()
                .filter(result -> !result.allPassed() || result.note() != null)
                .toList();
        if (!needingAttention.isEmpty()) {
            out.append("\n## Details of cases that did not pass\n");
            for (CaseResult result : needingAttention) {
                appendDetails(out, result);
            }
        }

        out.append("\n## Limits\n\n");
        out.append("- The golden set is small (").append(caseCount()).append(" cases), so one case moves the "
                + "numbers noticeably.\n");
        out.append("- The judge is the same model family as the system it judges, which tends to favour its own "
                + "style.\n");
        out.append("- Model output is not deterministic: compare runs, not single results.\n");
        return out.toString();
    }

    private static void appendDetails(StringBuilder out, CaseResult result) {
        out.append("\n### ").append(cell(result.goldenCase().id())).append("\n\n");
        out.append("Source: ").append(cell(result.goldenCase().source())).append("\n\n");
        for (CheckResult check : result.failedChecks()) {
            out.append("- **").append(cell(check.name())).append("**: ").append(cell(check.detail())).append("\n");
        }
        if (result.insight() != null) {
            out.append("- Root cause given: ").append(cell(result.insight().rootCause())).append("\n");
            out.append("- Suggested fix given: ").append(cell(result.insight().suggestedFix())).append("\n");
        }
        if (result.judge() != null && !result.judge().rationale().isEmpty()) {
            out.append("- Judge: ").append(cell(result.judge().rationale())).append("\n");
        }
        if (result.note() != null) {
            out.append("- Note: ").append(cell(result.note())).append("\n");
        }
    }

    private static String percent(double fraction) {
        return String.format(Locale.ROOT, "%.1f%%", fraction * 100);
    }

    private static String score(OptionalDouble average) {
        return average.isPresent() ? String.format(Locale.ROOT, "%.1f / 5", average.getAsDouble()) : "-";
    }

    /** Keeps a value on one line and from breaking a table. */
    private static String cell(String text) {
        if (text == null) {
            return "-";
        }
        return text.replace("|", "\\|").replaceAll("\\s*\\R\\s*", " ").strip();
    }
}
