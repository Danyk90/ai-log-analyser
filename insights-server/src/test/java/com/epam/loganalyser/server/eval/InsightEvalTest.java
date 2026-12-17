package com.epam.loganalyser.server.eval;

import com.epam.loganalyser.server.ai.ChatClient;
import com.epam.loganalyser.server.ai.InsightClient;
import com.epam.loganalyser.server.ai.InsightException;
import com.epam.loganalyser.server.ai.InsightResult;
import com.epam.loganalyser.server.ai.PromptBuilder;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the real analysis path against the real DIAL for every golden case, scores the results with automatic
 * checks and the LLM judge, and writes {@code target/eval-report.md}.
 *
 * <p>Excluded from the normal build because it needs network access and costs money. Run it with
 * {@code mvnw.cmd -pl insights-server verify -Peval}, with the DIAL settings in the environment or in {@code .env}.
 * It fails if the check pass rate is below {@code -Deval.minPassRate} (default 0.6), after writing the report.
 */
@Tag("eval")
@SpringBootTest(properties = "insight.ai.provider=dial")
class InsightEvalTest {

    private static final Logger log = LoggerFactory.getLogger(InsightEvalTest.class);

    static final Path REPORT_FILE = Path.of("target", "eval-report.md");
    static final double DEFAULT_MIN_PASS_RATE = 0.6;

    @Autowired
    private InsightClient insightClient;
    @Autowired
    private ChatClient chatClient;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void analysesTheGoldenSetAndWritesTheReport() throws IOException {
        LlmJudge judge = new LlmJudge(chatClient, objectMapper);
        List<CaseResult> results = GoldenSet.load().stream().map(goldenCase -> evaluate(goldenCase, judge)).toList();

        String model = results.stream().map(CaseResult::insight).filter(Objects::nonNull)
                .map(InsightResult::model).findFirst().orElse("unknown");
        EvalReport report = new EvalReport(model, PromptBuilder.PROMPT_VERSION, Instant.now(), results);
        report.write(REPORT_FILE);

        log.info("Eval: {}/{} cases passed every check, check pass rate {}%, report written to {}",
                report.casesFullyPassed(), report.caseCount(), Math.round(report.checkPassRate() * 100),
                REPORT_FILE.toAbsolutePath());
        assertThat(report.checkPassRate())
                .as("check pass rate, see %s", REPORT_FILE)
                .isGreaterThanOrEqualTo(minPassRate());
    }

    private CaseResult evaluate(GoldenCase goldenCase, LlmJudge judge) {
        InsightResult insight = null;
        String note = null;
        try {
            insight = insightClient.explain(goldenCase.error());
        } catch (InsightException e) {
            note = "Analysis failed: " + e.getMessage();
        }
        JudgeScore score = null;
        if (insight != null) {
            try {
                score = judge.score(goldenCase, insight);
            } catch (InsightException e) {
                note = "Judge failed: " + e.getMessage();
            }
        }
        return new CaseResult(goldenCase, insight, InsightChecks.check(goldenCase, insight), score, note);
    }

    private static double minPassRate() {
        return Double.parseDouble(System.getProperty("eval.minPassRate", Double.toString(DEFAULT_MIN_PASS_RATE)));
    }
}
