package com.epam.loganalyser.server.web.api;

import com.epam.loganalyser.server.ai.AiProperties;
import com.epam.loganalyser.server.ai.ErrorContext;
import com.epam.loganalyser.server.ai.InsightClient;
import com.epam.loganalyser.server.ai.InsightException;
import com.epam.loganalyser.server.ai.InsightResult;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;

/**
 * Calls the AI for an error without storing anything, to show the AI integration on its own.
 */
@RestController
@RequestMapping("/api/insights")
public class InsightPreviewController {

    private final InsightClient insightClient;
    private final AiProperties properties;
    private final Clock clock;

    public InsightPreviewController(InsightClient insightClient, AiProperties properties, Clock clock) {
        this.insightClient = insightClient;
        this.properties = properties;
        this.clock = clock;
    }

    @PostMapping("/preview")
    public InsightPreview preview(@Valid @RequestBody ErrorContext error) {
        long started = clock.millis();
        InsightResult insight = insightClient.explain(error);
        return new InsightPreview(properties.provider(), clock.millis() - started, insight);
    }

    @ExceptionHandler(InsightException.class)
    ProblemDetail handleInsightFailure(InsightException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, e.getMessage());
    }

    public record InsightPreview(String provider, long analysisMs, InsightResult insight) {
    }
}
