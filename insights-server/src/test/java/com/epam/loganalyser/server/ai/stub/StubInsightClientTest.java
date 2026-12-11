package com.epam.loganalyser.server.ai.stub;

import com.epam.loganalyser.server.ai.ErrorContext;
import com.epam.loganalyser.server.ai.InsightResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StubInsightClientTest {

    @Test
    void returnsCannedInsightLabelledAsStub() {
        InsightResult result = new StubInsightClient().explain(new ErrorContext("order-service",
                "java.lang.NullPointerException", "Checkout failed", "java.lang.NullPointerException"));

        assertThat(result.summary()).isEqualTo("NullPointerException in order-service.");
        assertThat(result.model()).isEqualTo(StubInsightClient.MODEL);
        assertThat(result.severity()).isNotNull();
        assertThat(result.rootCause()).isNotBlank();
        assertThat(result.suggestedFix()).isNotBlank();
    }
}
