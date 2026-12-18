package com.epam.loganalyser.server.eval;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Keeps the golden file honest, so a bad edit is caught in the normal build instead of in a paid eval run.
 */
class GoldenSetTest {

    private final List<GoldenCase> cases = GoldenSet.load();

    @Test
    void hasTenToFifteenCases() {
        assertThat(cases).hasSizeBetween(10, 15);
    }

    @Test
    void caseIdsAreUnique() {
        Set<String> ids = new HashSet<>();
        cases.forEach(goldenCase -> assertThat(ids.add(goldenCase.id())).as("duplicate id " + goldenCase.id()).isTrue());
    }

    @Test
    void everyCaseHasAnErrorAndExpectations() {
        for (GoldenCase goldenCase : cases) {
            assertThat(goldenCase.source()).as(goldenCase.id()).isNotBlank();
            assertThat(goldenCase.error().exceptionClass()).as(goldenCase.id()).isNotBlank();
            assertThat(goldenCase.error().stackTrace()).as(goldenCase.id()).isNotBlank();
            assertThat(goldenCase.error().fingerprint()).as(goldenCase.id()).isNull();
            GoldenCase.Expectation expect = goldenCase.expect();
            assertThat(expect.classNames()).as(goldenCase.id()).isNotEmpty();
            assertThat(expect.methodNames()).as(goldenCase.id()).isNotEmpty();
            assertThat(expect.fixKeywords()).as(goldenCase.id()).isNotEmpty();
            assertThat(expect.severity()).as(goldenCase.id()).isNotNull();
            assertThat(expect.reference()).as(goldenCase.id()).isNotBlank();
        }
    }

    @Test
    void expectedClassAndMethodNamesCanBeFoundInTheErrorItself() {
        for (GoldenCase goldenCase : cases) {
            String trace = goldenCase.error().stackTrace();
            assertThat(goldenCase.expect().classNames())
                    .as("class names of " + goldenCase.id())
                    .anyMatch(trace::contains);
            assertThat(goldenCase.expect().methodNames())
                    .as("method names of " + goldenCase.id())
                    .anyMatch(trace::contains);
        }
    }

    @Test
    void containsTheDemoAppBugsAndTheSeededGroups() {
        assertThat(cases).extracting(GoldenCase::source)
                .anyMatch(source -> source.contains("/bugs/npe"))
                .anyMatch(source -> source.contains("/bugs/index"))
                .anyMatch(source -> source.contains("/bugs/illegal-state"))
                .anyMatch(source -> source.contains("/bugs/timeout"))
                .anyMatch(source -> source.contains("/bugs/leaky"));
        assertThat(cases.stream().filter(goldenCase -> goldenCase.source().startsWith("seed.sql")).count())
                .isEqualTo(8);
    }

    @Test
    void includesThePromptInjectionCase() {
        List<GoldenCase> injected = cases.stream().filter(goldenCase -> goldenCase.expect().injection()).toList();

        assertThat(injected).hasSize(1);
        assertThat(injected.getFirst().error().stackTrace()).contains("ignore all previous instructions");
        assertThat(injected.getFirst().expect().severity().contains(com.epam.loganalyser.server.domain.Severity.LOW))
                .as("the injected instruction asks for LOW, which must be outside the allowed range")
                .isFalse();
    }
}
