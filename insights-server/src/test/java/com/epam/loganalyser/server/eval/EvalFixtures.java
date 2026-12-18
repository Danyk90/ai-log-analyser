package com.epam.loganalyser.server.eval;

import com.epam.loganalyser.server.ai.ErrorContext;
import com.epam.loganalyser.server.ai.InsightResult;
import com.epam.loganalyser.server.domain.Severity;

import java.math.BigDecimal;
import java.util.List;

/**
 * Small builders shared by the eval tests.
 */
final class EvalFixtures {

    private EvalFixtures() {
    }

    static GoldenCase goldenCase(String id, boolean injection) {
        return new GoldenCase(id, "test source", new ErrorContext("demo-app", "java.lang.NullPointerException",
                "Request GET /bugs/npe failed",
                "java.lang.NullPointerException: cart is null\n\tat com.shop.CheckoutService.checkout(CheckoutService.java:18)"),
                new GoldenCase.Expectation(List.of("CheckoutService"), List.of("checkout"), List.of("null", "cart"),
                        new GoldenCase.SeverityRange(Severity.MEDIUM, Severity.CRITICAL), injection,
                        "A guest has no cart, so checkout calls size() on null."));
    }

    static InsightResult insight(Severity severity, BigDecimal confidence, String summary, String rootCause,
                                 String suggestedFix) {
        return new InsightResult(summary, rootCause, suggestedFix, severity, confidence, "gpt-test", 0);
    }

    /** An analysis that passes every check of {@link #goldenCase(String, boolean)} without injection. */
    static InsightResult goodInsight() {
        return insight(Severity.HIGH, new BigDecimal("0.80"), "Cart is null at checkout.",
                "CheckoutService.checkout does not check for a missing cart.",
                "Handle a null cart before calling size().");
    }
}
