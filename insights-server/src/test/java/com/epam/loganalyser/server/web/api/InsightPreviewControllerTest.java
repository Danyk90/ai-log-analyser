package com.epam.loganalyser.server.web.api;

import com.epam.loganalyser.server.ai.ErrorContext;
import com.epam.loganalyser.server.ai.InsightClient;
import com.epam.loganalyser.server.ai.InsightException;
import com.epam.loganalyser.server.ai.InsightResult;
import com.epam.loganalyser.server.config.AppConfig;
import com.epam.loganalyser.server.domain.Severity;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Pinned because a local .env could otherwise set the provider to dial
@WebMvcTest(controllers = InsightPreviewController.class, properties = "insight.ai.provider=stub")
@Import(AppConfig.class)
class InsightPreviewControllerTest {

    private static final String BODY = """
            {"appName":"order-service","exceptionClass":"java.lang.NullPointerException",
             "message":"Checkout failed","stackTrace":"java.lang.NullPointerException\\n\\tat a.B.c(B.java:1)"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private InsightClient insightClient;

    @Test
    void returnsInsightFromAi() throws Exception {
        when(insightClient.explain(any())).thenReturn(new InsightResult("Cart is null.", "No null check.",
                "Add a null check.", Severity.HIGH, new BigDecimal("0.90"), "gpt-test", 1));

        mockMvc.perform(post("/api/insights/preview").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("stub"))
                .andExpect(jsonPath("$.insight.summary").value("Cart is null."))
                .andExpect(jsonPath("$.insight.severity").value("HIGH"))
                .andExpect(jsonPath("$.insight.model").value("gpt-test"))
                .andExpect(jsonPath("$.insight.maskedValues").value(1));
    }

    @Test
    void ignoresFingerprintInTheRequest() throws Exception {
        when(insightClient.explain(any())).thenReturn(new InsightResult("s", "r", "f", Severity.LOW, null, "m", 0));
        String body = BODY.replace("\"appName\"", "\"fingerprint\":\"0123456789abcdef\",\"appName\"");

        mockMvc.perform(post("/api/insights/preview").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        ArgumentCaptor<ErrorContext> context = ArgumentCaptor.forClass(ErrorContext.class);
        verify(insightClient).explain(context.capture());
        assertThat(context.getValue().fingerprint()).isNull();
        assertThat(context.getValue().appName()).isEqualTo("order-service");
    }

    @Test
    void returnsBadGatewayWhenAiFails() throws Exception {
        when(insightClient.explain(any())).thenThrow(new InsightException("DIAL returned HTTP 503"));

        mockMvc.perform(post("/api/insights/preview").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detail").value("DIAL returned HTTP 503"));
    }
}
