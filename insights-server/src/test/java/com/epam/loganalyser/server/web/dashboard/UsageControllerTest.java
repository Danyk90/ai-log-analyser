package com.epam.loganalyser.server.web.dashboard;

import com.epam.loganalyser.server.domain.LlmPurpose;
import com.epam.loganalyser.server.domain.LlmUsageByDay;
import com.epam.loganalyser.server.domain.LlmUsageByPurpose;
import com.epam.loganalyser.server.observability.UsageReport;
import com.epam.loganalyser.server.observability.UsageReportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UsageController.class)
class UsageControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UsageReportService usageReportService;

    @Test
    void showsTotalsPerPurposeAndDayWithCost() throws Exception {
        when(usageReportService.report()).thenReturn(new UsageReport(
                List.of(new LlmUsageByPurpose(LlmPurpose.ANALYSIS, 8, 1, 4000, 800, new BigDecimal("0.012300"), 950)),
                List.of(new LlmUsageByDay(LocalDate.of(2026, 12, 17), 8, 4000, 800, new BigDecimal("0.012300"))),
                58, 8, true));

        mockMvc.perform(get("/usage"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ANALYSIS")))
                .andExpect(content().string(containsString("4,800")))
                .andExpect(content().string(containsString("950 ms")))
                .andExpect(content().string(containsString("$0.0123")))
                .andExpect(content().string(containsString("2026-12-17")))
                .andExpect(content().string(containsString("58 errors received, 8 analysis calls made")))
                .andExpect(content().string(containsString(">50<")))
                .andExpect(content().string(not(containsString("no model prices are set"))));
    }

    @Test
    void explainsMissingPricesAndEmptyUsage() throws Exception {
        when(usageReportService.report()).thenReturn(new UsageReport(List.of(), List.of(), 3, 0, false));

        mockMvc.perform(get("/usage"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No model calls recorded yet.")))
                .andExpect(content().string(containsString("no model prices are set")));
    }
}
