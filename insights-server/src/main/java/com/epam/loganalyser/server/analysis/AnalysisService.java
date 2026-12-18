package com.epam.loganalyser.server.analysis;

import com.epam.loganalyser.server.ai.ErrorContext;
import com.epam.loganalyser.server.ai.InsightClient;
import com.epam.loganalyser.server.ai.InsightException;
import com.epam.loganalyser.server.ai.InsightResult;
import com.epam.loganalyser.server.domain.AiInsight;
import com.epam.loganalyser.server.domain.AiInsightRepository;
import com.epam.loganalyser.server.domain.ErrorEvent;
import com.epam.loganalyser.server.domain.ErrorEventRepository;
import com.epam.loganalyser.server.domain.ErrorGroup;
import com.epam.loganalyser.server.domain.ErrorGroupChangedEvent;
import com.epam.loganalyser.server.domain.ErrorGroupNotFoundException;
import com.epam.loganalyser.server.domain.ErrorGroupRepository;
import com.epam.loganalyser.server.domain.GroupStatus;
import com.epam.loganalyser.server.ingest.NewErrorGroupEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Runs the AI analysis of an error group and stores the result.
 */
@Service
public class AnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisService.class);

    static final int MAX_SUMMARY_LENGTH = 1000;
    static final int MAX_DETAIL_LENGTH = 2000;

    private final InsightClient insightClient;
    private final ErrorGroupRepository groupRepository;
    private final ErrorEventRepository eventRepository;
    private final AiInsightRepository insightRepository;
    private final TransactionTemplate transactionTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public AnalysisService(InsightClient insightClient, ErrorGroupRepository groupRepository,
                           ErrorEventRepository eventRepository, AiInsightRepository insightRepository,
                           TransactionTemplate transactionTemplate, ApplicationEventPublisher eventPublisher,
                           Clock clock) {
        this.insightClient = insightClient;
        this.groupRepository = groupRepository;
        this.eventRepository = eventRepository;
        this.insightRepository = insightRepository;
        this.transactionTemplate = transactionTemplate;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /**
     * Analyses a new error group in the background, so ingestion returns without waiting for the AI.
     */
    @Async
    @EventListener
    public void onNewErrorGroup(NewErrorGroupEvent event) {
        analyze(event.fingerprint());
    }

    /**
     * Calls the AI for the group's latest event and stores the insight. Only AI failures are handled
     * here: the group is marked {@link GroupStatus#ANALYSIS_FAILED} so it can be retried from the dashboard.
     * Any other exception is a bug and propagates.
     *
     * <p>The AI call runs outside a transaction, so a slow model never holds a database connection;
     * only the writes are transactional.
     *
     * @throws ErrorGroupNotFoundException if no group exists for the fingerprint
     */
    public AnalysisOutcome analyze(String fingerprint) {
        ErrorGroup group = groupRepository.findById(fingerprint)
                .orElseThrow(() -> new ErrorGroupNotFoundException(fingerprint));
        ErrorEvent latest = eventRepository.findFirstByFingerprintOrderByOccurredAtDesc(fingerprint)
                .orElseThrow(() -> new IllegalStateException("Error group " + fingerprint + " has no events"));

        long started = clock.millis();
        InsightResult result;
        try {
            result = insightClient.explain(new ErrorContext(group.getAppName(), group.getExceptionClass(),
                    latest.getMessage(), latest.getStackTrace(), fingerprint));
        } catch (InsightException e) {
            log.warn("AI analysis failed for {}: {}", fingerprint, e.getMessage(), e);
            updateStatus(fingerprint, GroupStatus.ANALYSIS_FAILED);
            eventPublisher.publishEvent(
                    new ErrorGroupChangedEvent(fingerprint, ErrorGroupChangedEvent.Change.ANALYSIS_FAILED));
            return AnalysisOutcome.FAILED;
        }
        int analysisMs = (int) (clock.millis() - started);

        transactionTemplate.executeWithoutResult(status -> {
            saveInsight(fingerprint, result, analysisMs);
            groupRepository.findById(fingerprint).ifPresent(g -> g.setStatus(GroupStatus.ANALYZED));
        });
        // After commit, so the live dashboard reloads into the stored insight
        eventPublisher.publishEvent(new ErrorGroupChangedEvent(fingerprint, ErrorGroupChangedEvent.Change.ANALYZED));
        log.info("Analyzed {} with {} in {} ms", fingerprint, result.model(), analysisMs);
        return AnalysisOutcome.ANALYZED;
    }

    private void updateStatus(String fingerprint, GroupStatus status) {
        transactionTemplate.executeWithoutResult(
                tx -> groupRepository.findById(fingerprint).ifPresent(g -> g.setStatus(status)));
    }

    /** Updates the group's existing insight in place, or creates the first one. */
    private void saveInsight(String fingerprint, InsightResult result, int analysisMs) {
        String summary = truncate(result.summary(), MAX_SUMMARY_LENGTH);
        String rootCause = truncate(result.rootCause(), MAX_DETAIL_LENGTH);
        String suggestedFix = truncate(result.suggestedFix(), MAX_DETAIL_LENGTH);
        LocalDateTime analyzedAt = LocalDateTime.now(clock);
        insightRepository.findByFingerprint(fingerprint).ifPresentOrElse(
                existing -> existing.update(summary, rootCause, suggestedFix, result.severity(),
                        result.confidence(), result.model(), analysisMs, result.maskedValues(), analyzedAt),
                () -> insightRepository.save(new AiInsight(fingerprint, summary, rootCause, suggestedFix,
                        result.severity(), result.confidence(), result.model(), analysisMs, result.maskedValues(),
                        analyzedAt)));
    }

    private static String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
