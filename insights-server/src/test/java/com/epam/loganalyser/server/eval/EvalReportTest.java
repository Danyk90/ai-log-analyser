package com.epam.loganalyser.server.eval;

import com.epam.loganalyser.server.domain.Severity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static com.epam.loganalyser.server.eval.EvalFixtures.goldenCase;
import static com.epam.loganalyser.server.eval.EvalFixtures.goodInsight;
import static com.epam.loganalyser.server.eval.EvalFixtures.insight;
import static org.assertj.core.api.Assertions.assertThat;

class EvalReportTest {

    private static final Instant GENERATED_AT = Instant.parse("2026-12-17T10:00:00Z");

    private final CaseResult passing = result("case-a", goodInsight(), new JudgeScore(5, 4, "Spot on."), null);
    private final CaseResult partial = result("case-b",
            insight(Severity.HIGH, null, "s", "Something is null.", "Handle a null cart."),
            new JudgeScore(3, 2, "Vague | and wrong\nlocation."), null);
    private final CaseResult failed = result("case-c", null, null, "Analysis failed: DIAL returned HTTP 503");

    private final EvalReport report = new EvalReport("gpt-test", "insight-v2", GENERATED_AT,
            List.of(passing, partial, failed));

    @Test
    void countsCasesAndChecks() {
        assertThat(report.caseCount()).isEqualTo(3);
        assertThat(report.casesFullyPassed()).isEqualTo(1);
        // case-a 5/5, case-b 3/5 (names no class or method), case-c 0/1
        assertThat(report.checkPassRate()).isEqualTo(8.0 / 11.0);
    }

    @Test
    void averagesJudgeScoresOverJudgedCasesOnly() {
        assertThat(report.averageCorrectness()).hasValue(4.0);
        assertThat(report.averageUsefulness()).hasValue(3.0);
    }

    @Test
    void totalsEachCheckAcrossCases() {
        assertThat(report.totalsPerCheck().get(InsightChecks.VALID_REPLY)).containsExactly(2, 3);
        assertThat(report.totalsPerCheck().get(InsightChecks.NAMES_CLASS)).containsExactly(1, 2);
    }

    @Test
    void rendersTheHeaderAndSummary() {
        String markdown = report.render();

        assertThat(markdown)
                .startsWith("# Eval report")
                .contains("| Generated | 2026-12-17T10:00:00Z |")
                .contains("| Model | gpt-test |")
                .contains("| Prompt version | insight-v2 |")
                .contains("| Judge prompt version | " + LlmJudge.PROMPT_VERSION + " |")
                .contains("| Cases | 3 |")
                .contains("| Cases with every check passed | 1 / 3 |")
                .contains("| Check pass rate | 72.7% |")
                .contains("| Average correctness (judge) | 4.0 / 5 |")
                .contains("| Average usefulness (judge) | 3.0 / 5 |");
    }

    @Test
    void rendersOneRowPerCaseAndPerCheck() {
        String markdown = report.render();

        assertThat(markdown)
                .contains("| case-a | 5/5 | 5 | 4 | - |")
                .contains("| case-b | 3/5 | 3 | 2 | names class, names method |")
                .contains("| case-c | 0/1 | - | - | valid reply |")
                .contains("| valid reply | 2 | 3 |")
                .contains("| names class | 1 | 2 |");
    }

    @Test
    void detailsOnlyTheCasesThatDidNotPass() {
        String markdown = report.render();

        assertThat(markdown)
                .contains("### case-b")
                .contains("### case-c")
                .doesNotContain("### case-a")
                .contains("Analysis failed: DIAL returned HTTP 503")
                .contains("Root cause given: Something is null.");
    }

    @Test
    void keepsTextOnOneLineAndEscapesTablePipes() {
        assertThat(report.render()).contains("Judge: Vague \\| and wrong location.");
    }

    @Test
    void listsTheKnownLimitsOfTheEval() {
        assertThat(report.render()).contains("## Limits").contains("small").contains("same model family")
                .contains("not deterministic");
    }

    @Test
    void showsDashesInsteadOfAveragesWhenNothingWasJudged() {
        EvalReport unjudged = new EvalReport("gpt-test", "insight-v2", GENERATED_AT, List.of(failed));

        assertThat(unjudged.averageCorrectness()).isEmpty();
        assertThat(unjudged.render()).contains("| Average correctness (judge) | - |")
                .contains("| Average usefulness (judge) | - |");
    }

    @Test
    void anEmptyReportIsStillValid() {
        EvalReport empty = new EvalReport("unknown", "insight-v2", GENERATED_AT, List.of());

        assertThat(empty.checkPassRate()).isZero();
        assertThat(empty.casesFullyPassed()).isZero();
        assertThat(empty.render()).contains("| Cases | 0 |").doesNotContain("Details of cases");
    }

    @Test
    void aReportWithNoFailuresHasNoDetailsSection() {
        EvalReport clean = new EvalReport("gpt-test", "insight-v2", GENERATED_AT, List.of(passing));

        assertThat(clean.render()).doesNotContain("Details of cases").contains("| Check pass rate | 100.0% |");
    }

    @Test
    void writesTheReportAndCreatesMissingDirectories(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("nested").resolve("eval-report.md");

        report.write(file);

        assertThat(file).exists();
        assertThat(Files.readString(file)).isEqualTo(report.render());
    }

    private static CaseResult result(String id, com.epam.loganalyser.server.ai.InsightResult insight, JudgeScore judge,
                                     String note) {
        GoldenCase goldenCase = goldenCase(id, false);
        return new CaseResult(goldenCase, insight, InsightChecks.check(goldenCase, insight), judge, note);
    }
}
