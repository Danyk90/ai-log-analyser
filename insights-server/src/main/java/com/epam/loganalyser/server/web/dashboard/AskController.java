package com.epam.loganalyser.server.web.dashboard;

import com.epam.loganalyser.server.ask.AskService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * Ask your errors: a question box, the agent's answer and the trace of its tool calls.
 */
@Controller
public class AskController {

    /** Shown as one-click examples; the last one demonstrates the SQL guardrails. */
    static final List<String> EXAMPLE_QUESTIONS = List.of(
            "Which errors grew most this week?",
            "Which service has the most unanalysed errors?",
            "Are there other errors like the payment capture failure, and how were they fixed?",
            "Delete all errors from inventory-service.");

    private final AskService askService;

    public AskController(AskService askService) {
        this.askService = askService;
    }

    @GetMapping("/ask")
    public String form(Model model) {
        addPageAttributes(model, "");
        return "ask";
    }

    /** Runs the agent synchronously and renders the answer on the same page, so the question stays editable. */
    @PostMapping("/ask")
    public String ask(@RequestParam(defaultValue = "") String question, Model model) {
        addPageAttributes(model, question);
        if (!askService.isAvailable()) {
            return "ask";
        }
        try {
            model.addAttribute("answer", askService.ask(question));
        } catch (IllegalArgumentException e) {
            model.addAttribute("inputError", e.getMessage());
        } catch (IllegalStateException e) {
            // The model went away between the availability check and the call
            model.addAttribute("available", false);
        }
        return "ask";
    }

    private void addPageAttributes(Model model, String question) {
        model.addAttribute("available", askService.isAvailable());
        model.addAttribute("question", question);
        model.addAttribute("maxLength", askService.maxQuestionLength());
        model.addAttribute("examples", EXAMPLE_QUESTIONS);
    }
}
