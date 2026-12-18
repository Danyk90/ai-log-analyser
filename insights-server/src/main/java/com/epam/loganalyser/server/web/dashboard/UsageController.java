package com.epam.loganalyser.server.web.dashboard;

import com.epam.loganalyser.server.observability.UsageReportService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Usage page: model calls, tokens and estimated cost, and the calls saved by grouping errors.
 */
@Controller
public class UsageController {

    private final UsageReportService usageReportService;

    public UsageController(UsageReportService usageReportService) {
        this.usageReportService = usageReportService;
    }

    @GetMapping("/usage")
    public String usage(Model model) {
        model.addAttribute("report", usageReportService.report());
        model.addAttribute("days", UsageReportService.DAYS);
        return "usage";
    }
}
