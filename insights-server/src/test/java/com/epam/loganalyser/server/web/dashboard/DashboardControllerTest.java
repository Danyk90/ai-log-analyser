package com.epam.loganalyser.server.web.dashboard;

import com.epam.loganalyser.server.analysis.AnalysisOutcome;
import com.epam.loganalyser.server.analysis.AnalysisService;
import com.epam.loganalyser.server.domain.AiInsight;
import com.epam.loganalyser.server.domain.AiInsightRepository;
import com.epam.loganalyser.server.domain.ErrorEvent;
import com.epam.loganalyser.server.domain.ErrorEventRepository;
import com.epam.loganalyser.server.domain.ErrorGroup;
import com.epam.loganalyser.server.domain.ErrorGroupNotFoundException;
import com.epam.loganalyser.server.domain.ErrorGroupRepository;
import com.epam.loganalyser.server.domain.LlmCall;
import com.epam.loganalyser.server.domain.LlmCallRepository;
import com.epam.loganalyser.server.domain.LlmPurpose;
import com.epam.loganalyser.server.domain.Severity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DashboardController.class)
class DashboardControllerTest {

    private static final String FINGERPRINT = "0123456789abcdef";
    private static final LocalDateTime SEEN = LocalDateTime.of(2026, 12, 11, 9, 0);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ErrorGroupRepository groupRepository;
    @MockitoBean
    private ErrorEventRepository eventRepository;
    @MockitoBean
    private AiInsightRepository insightRepository;
    @MockitoBean
    private LlmCallRepository llmCallRepository;
    @MockitoBean
    private AnalysisService analysisService;

    private final ErrorGroup group = new ErrorGroup(FINGERPRINT, "order-service", "java.lang.NullPointerException", SEEN);
    private final AiInsight insight = new AiInsight(FINGERPRINT, "Cart is null at checkout.", "No null check.",
            "Validate the cart.", Severity.HIGH, new BigDecimal("0.85"), "gpt-test", 1234, 0, SEEN);

    @Test
    void listShowsGroupsWithSummary() throws Exception {
        when(groupRepository.findAllByOrderByLastSeenDesc()).thenReturn(List.of(group));
        when(insightRepository.findAll()).thenReturn(List.of(insight));

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("NullPointerException")))
                .andExpect(content().string(containsString("Cart is null at checkout.")))
                .andExpect(content().string(containsString("/errors/" + FINGERPRINT)));
    }

    @Test
    void detailShowsInsightAndEvents() throws Exception {
        when(groupRepository.findById(FINGERPRINT)).thenReturn(Optional.of(group));
        when(insightRepository.findByFingerprint(FINGERPRINT)).thenReturn(Optional.of(insight));
        when(eventRepository.findTop10ByFingerprintOrderByOccurredAtDesc(FINGERPRINT)).thenReturn(List.of(
                new ErrorEvent("order-service", "CheckoutService", SEEN, "ERROR", null, null, "Checkout failed",
                        "java.lang.NullPointerException", "java.lang.NullPointerException: boom", FINGERPRINT)));

        mockMvc.perform(get("/errors/" + FINGERPRINT))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No null check.")))
                .andExpect(content().string(containsString("Validate the cart.")))
                .andExpect(content().string(containsString("gpt-test")))
                .andExpect(content().string(containsString("1234 ms")))
                .andExpect(content().string(containsString("Checkout failed")))
                .andExpect(content().string(not(containsString("masked before sending"))))
                .andExpect(content().string(not(containsString("Model latency"))));
    }

    @Test
    void detailShowsUsageOfTheAnalysisCallAndMaskedValues() throws Exception {
        AiInsight maskedInsight = new AiInsight(FINGERPRINT, "Login failed.", "Bad password.", "Check the input.",
                Severity.MEDIUM, null, "gpt-test", 1300, 3, SEEN);
        when(groupRepository.findById(FINGERPRINT)).thenReturn(Optional.of(group));
        when(insightRepository.findByFingerprint(FINGERPRINT)).thenReturn(Optional.of(maskedInsight));
        when(eventRepository.findTop10ByFingerprintOrderByOccurredAtDesc(FINGERPRINT)).thenReturn(List.of());
        when(llmCallRepository.findFirstByFingerprintAndPurposeAndSuccessTrueOrderByCreatedAtDesc(
                FINGERPRINT, LlmPurpose.ANALYSIS)).thenReturn(Optional.of(new LlmCall(LlmPurpose.ANALYSIS,
                FINGERPRINT, "gpt-test", "insight-v2", 700, 200, 1100, new BigDecimal("0.001200"), true, SEEN)));

        mockMvc.perform(get("/errors/" + FINGERPRINT))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("3 values were masked before sending to the AI.")))
                .andExpect(content().string(containsString("900")))
                .andExpect(content().string(containsString("1100 ms")))
                .andExpect(content().string(containsString("$0.001200")))
                .andExpect(content().string(containsString("insight-v2")));
    }

    @Test
    void detailOfGroupWithoutInsightOffersAnalysis() throws Exception {
        when(groupRepository.findById(FINGERPRINT)).thenReturn(Optional.of(group));
        when(insightRepository.findByFingerprint(FINGERPRINT)).thenReturn(Optional.empty());
        when(eventRepository.findTop10ByFingerprintOrderByOccurredAtDesc(FINGERPRINT)).thenReturn(List.of());

        mockMvc.perform(get("/errors/" + FINGERPRINT))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Analyze now")));
    }

    @Test
    void unknownGroupIsNotFound() throws Exception {
        when(groupRepository.findById("missing")).thenReturn(Optional.empty());

        mockMvc.perform(get("/errors/missing")).andExpect(status().isNotFound());
    }

    @Test
    void analyzeRunsAnalysisAndRedirectsToDetail() throws Exception {
        when(analysisService.analyze(FINGERPRINT)).thenReturn(AnalysisOutcome.ANALYZED);

        mockMvc.perform(post("/errors/" + FINGERPRINT + "/analyze"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/errors/" + FINGERPRINT))
                .andExpect(flash().attribute("notice", "AI analysis complete."));
        verify(analysisService).analyze(FINGERPRINT);
    }

    @Test
    void analyzeFailureShowsRetryNotice() throws Exception {
        when(analysisService.analyze(FINGERPRINT)).thenReturn(AnalysisOutcome.FAILED);

        mockMvc.perform(post("/errors/" + FINGERPRINT + "/analyze"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("notice", "AI analysis failed. Check the server log and try again."));
    }

    @Test
    void analyzeUnknownGroupIsNotFound() throws Exception {
        when(analysisService.analyze("missing")).thenThrow(new ErrorGroupNotFoundException("missing"));

        mockMvc.perform(post("/errors/missing/analyze")).andExpect(status().isNotFound());
    }
}
