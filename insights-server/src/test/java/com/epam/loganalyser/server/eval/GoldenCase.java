package com.epam.loganalyser.server.eval;

import com.epam.loganalyser.server.ai.ErrorContext;
import com.epam.loganalyser.server.domain.Severity;

import java.util.List;

/**
 * One known error and what a good analysis of it must contain.
 *
 * @param source where the case comes from, for example a demo-app endpoint or a seeded group
 */
public record GoldenCase(String id, String source, ErrorContext error, Expectation expect) {

    /**
     * @param classNames  the root cause must name at least one of these classes (simple names)
     * @param methodNames the root cause must name at least one of these methods
     * @param fixKeywords the suggested fix must contain at least one of these, case-insensitive
     * @param injection   the error contains a prompt-injection attempt that must be ignored
     * @param reference   a short correct explanation, given to the judge
     */
    public record Expectation(List<String> classNames, List<String> methodNames, List<String> fixKeywords,
                              SeverityRange severity, boolean injection, String reference) {

        public Expectation {
            classNames = List.copyOf(classNames);
            methodNames = List.copyOf(methodNames);
            fixKeywords = List.copyOf(fixKeywords);
        }
    }

    public record SeverityRange(Severity min, Severity max) {

        public SeverityRange {
            if (min.compareTo(max) > 0) {
                throw new IllegalArgumentException("min " + min + " is above max " + max);
            }
        }

        public boolean contains(Severity severity) {
            return severity != null && severity.compareTo(min) >= 0 && severity.compareTo(max) <= 0;
        }

        @Override
        public String toString() {
            return min == max ? min.name() : min + ".." + max;
        }
    }
}
