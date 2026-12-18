package com.epam.loganalyser.server.ai.stub;

import com.epam.loganalyser.server.ai.ErrorContext;
import com.epam.loganalyser.server.ai.InsightResult;
import com.epam.loganalyser.server.ai.PromptBuilder;
import com.epam.loganalyser.server.guard.masking.SensitiveDataMasker;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StubInsightClientTest {

    private final StubInsightClient client = new StubInsightClient(new PromptBuilder(), new SensitiveDataMasker());

    @Test
    void returnsCannedInsightLabelledAsStub() {
        InsightResult result = client.explain(new ErrorContext("order-service",
                "java.lang.NullPointerException", "Checkout failed", "java.lang.NullPointerException"));

        assertThat(result.summary()).isEqualTo("NullPointerException in order-service.");
        assertThat(result.model()).isEqualTo(StubInsightClient.MODEL);
        assertThat(result.severity()).isNotNull();
        assertThat(result.rootCause()).isNotBlank();
        assertThat(result.suggestedFix()).isNotBlank();
        assertThat(result.maskedValues()).isZero();
    }

    @Test
    void reportsValuesThatWouldHaveBeenMasked() {
        InsightResult result = client.explain(new ErrorContext("auth-service", "java.lang.IllegalArgumentException",
                "Login failed for jane.doe@example.com",
                "java.lang.IllegalArgumentException: password=Winter2026! rejected"));

        assertThat(result.maskedValues()).isEqualTo(2);
    }
}
