package com.epam.loganalyser.server.web.dashboard;

import com.epam.loganalyser.server.analysis.AnalysisOutcome;
import com.epam.loganalyser.server.analysis.AnalysisService;
import com.epam.loganalyser.server.domain.AiInsight;
import com.epam.loganalyser.server.domain.AiInsightRepository;
import com.epam.loganalyser.server.domain.ErrorEventRepository;
import com.epam.loganalyser.server.domain.ErrorGroup;
import com.epam.loganalyser.server.domain.ErrorGroupNotFoundException;
import com.epam.loganalyser.server.domain.ErrorGroupRepository;
import com.epam.loganalyser.server.domain.LlmCallRepository;
import com.epam.loganalyser.server.domain.LlmPurpose;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Server-rendered dashboard: a list of error groups and a detail page with the AI insight.
 */
@Controller
public class DashboardController {

    private final ErrorGroupRepository groupRepository;
    private final ErrorEventRepository eventRepository;
    private final AiInsightRepository insightRepository;
    private final LlmCallRepository llmCallRepository;
    private final AnalysisService analysisService;

    public DashboardController(ErrorGroupRepository groupRepository, ErrorEventRepository eventRepository,
                               AiInsightRepository insightRepository, LlmCallRepository llmCallRepository,
                               AnalysisService analysisService) {
        this.groupRepository = groupRepository;
        this.eventRepository = eventRepository;
        this.insightRepository = insightRepository;
        this.llmCallRepository = llmCallRepository;
        this.analysisService = analysisService;
    }

    @GetMapping("/")
    public String list(Model model) {
        Map<String, AiInsight> insights = insightRepository.findAll().stream()
                .collect(Collectors.toMap(AiInsight::getFingerprint, Function.identity()));
        List<GroupRow> rows = groupRepository.findAllByOrderByLastSeenDesc().stream()
                .map(group -> new GroupRow(group, insights.get(group.getFingerprint())))
                .toList();
        model.addAttribute("rows", rows);
        return "errors";
    }

    @GetMapping("/errors/{fingerprint}")
    public String detail(@PathVariable String fingerprint, Model model) {
        ErrorGroup group = groupRepository.findById(fingerprint)
                .orElseThrow(() -> new ErrorGroupNotFoundException(fingerprint));
        model.addAttribute("group", group);
        model.addAttribute("insight", insightRepository.findByFingerprint(fingerprint).orElse(null));
        model.addAttribute("analysisCall", llmCallRepository
                .findFirstByFingerprintAndPurposeAndSuccessTrueOrderByCreatedAtDesc(fingerprint, LlmPurpose.ANALYSIS)
                .orElse(null));
        model.addAttribute("events", eventRepository.findTop10ByFingerprintOrderByOccurredAtDesc(fingerprint));
        return "error-detail";
    }

    /**
     * Runs the analysis synchronously, so the page shows the result as soon as it reloads.
     */
    @PostMapping("/errors/{fingerprint}/analyze")
    public String analyze(@PathVariable String fingerprint, RedirectAttributes redirect) {
        AnalysisOutcome outcome = analysisService.analyze(fingerprint);
        redirect.addFlashAttribute("notice", outcome == AnalysisOutcome.ANALYZED
                ? "AI analysis complete."
                : "AI analysis failed. Check the server log and try again.");
        return "redirect:/errors/" + fingerprint;
    }

    public record GroupRow(ErrorGroup group, AiInsight insight) {

        public String exceptionName() {
            String className = group.getExceptionClass();
            return className.substring(className.lastIndexOf('.') + 1);
        }
    }
}
