package com.epam.loganalyser.server.web.dashboard;

import com.epam.loganalyser.server.analysis.AnalysisService;
import com.epam.loganalyser.server.domain.AiInsight;
import com.epam.loganalyser.server.domain.AiInsightRepository;
import com.epam.loganalyser.server.domain.ErrorEventRepository;
import com.epam.loganalyser.server.domain.ErrorGroup;
import com.epam.loganalyser.server.domain.ErrorGroupRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;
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
    private final AnalysisService analysisService;

    public DashboardController(ErrorGroupRepository groupRepository, ErrorEventRepository eventRepository,
                               AiInsightRepository insightRepository, AnalysisService analysisService) {
        this.groupRepository = groupRepository;
        this.eventRepository = eventRepository;
        this.insightRepository = insightRepository;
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
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown error group"));
        model.addAttribute("group", group);
        model.addAttribute("insight", insightRepository.findByFingerprint(fingerprint).orElse(null));
        model.addAttribute("events", eventRepository.findTop10ByFingerprintOrderByOccurredAtDesc(fingerprint));
        return "error-detail";
    }

    /**
     * Runs the analysis synchronously, so the page shows the result as soon as it reloads.
     */
    @PostMapping("/errors/{fingerprint}/analyze")
    public String analyze(@PathVariable String fingerprint, RedirectAttributes redirect) {
        if (!groupRepository.existsById(fingerprint)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown error group");
        }
        boolean analysed = analysisService.analyze(fingerprint);
        redirect.addFlashAttribute("notice", analysed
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
