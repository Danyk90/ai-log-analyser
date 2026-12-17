package com.epam.loganalyser.server.web.api;

import com.epam.loganalyser.server.ai.AiProperties;
import com.epam.loganalyser.server.ai.ErrorContext;
import com.epam.loganalyser.server.ai.InsightClient;
import com.epam.loganalyser.server.ai.InsightResult;
import jakarta.validation.Valid;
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
        // A preview is not about a stored group, so a fingerprint in the request must not label the recorded call
        InsightResult insight = insightClient.explain(new ErrorContext(
                error.appName(), error.exceptionClass(), error.message(), error.stackTrace()));
        return new InsightPreview(properties.provider(), clock.millis() - started, insight);
    }

    public record InsightPreview(String provider, long analysisMs, InsightResult insight) {
    }
}
