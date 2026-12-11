package com.epam.loganalyser.server.analysis;

import com.epam.loganalyser.server.ai.ErrorContext;
import com.epam.loganalyser.server.ai.InsightClient;
import com.epam.loganalyser.server.ai.InsightResult;
import com.epam.loganalyser.server.domain.AiInsight;
import com.epam.loganalyser.server.domain.AiInsightRepository;
import com.epam.loganalyser.server.domain.ErrorEvent;
import com.epam.loganalyser.server.domain.ErrorEventRepository;
import com.epam.loganalyser.server.domain.ErrorGroup;
import com.epam.loganalyser.server.domain.ErrorGroupRepository;
import com.epam.loganalyser.server.domain.GroupStatus;
import com.epam.loganalyser.server.ingest.NewErrorGroupEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.NoSuchElementException;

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
    private final Clock clock;

    public AnalysisService(InsightClient insightClient, ErrorGroupRepository groupRepository,
                           ErrorEventRepository eventRepository, AiInsightRepository insightRepository,
                           TransactionTemplate transactionTemplate, Clock clock) {
        this.insightClient = insightClient;
        this.groupRepository = groupRepository;
        this.eventRepository = eventRepository;
        this.insightRepository = insightRepository;
        this.transactionTemplate = transactionTemplate;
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
     * Calls the AI for the group's latest event. On failure the group is marked
     * {@link GroupStatus#ANALYSIS_FAILED} so it can be retried from the dashboard.
     *
     * @return {@code true} if an insight was stored
     */
    public boolean analyze(String fingerprint) {
        ErrorGroup group = groupRepository.findById(fingerprint)
                .orElseThrow(() -> new NoSuchElementException("Unknown error group " + fingerprint));
        ErrorEvent latest = eventRepository.findFirstByFingerprintOrderByOccurredAtDesc(fingerprint)
                .orElseThrow(() -> new NoSuchElementException("No events for error group " + fingerprint));

        long started = clock.millis();
        InsightResult result;
        try {
            result = insightClient.explain(new ErrorContext(
                    group.getAppName(), group.getExceptionClass(), latest.getMessage(), latest.getStackTrace()));
        } catch (RuntimeException e) {
            log.warn("AI analysis failed for {}: {}", fingerprint, e.getMessage(), e);
            updateStatus(fingerprint, GroupStatus.ANALYSIS_FAILED);
            return false;
        }
        int analysisMs = (int) (clock.millis() - started);

        transactionTemplate.executeWithoutResult(status -> {
            insightRepository.findByFingerprint(fingerprint).ifPresent(insightRepository::delete);
            insightRepository.flush();
            insightRepository.save(toInsight(fingerprint, result, analysisMs));
            groupRepository.findById(fingerprint).ifPresent(g -> g.setStatus(GroupStatus.ANALYZED));
        });
        log.info("Analysed {} with {} in {} ms", fingerprint, result.model(), analysisMs);
        return true;
    }

    private void updateStatus(String fingerprint, GroupStatus status) {
        transactionTemplate.executeWithoutResult(
                tx -> groupRepository.findById(fingerprint).ifPresent(g -> g.setStatus(status)));
    }

    private AiInsight toInsight(String fingerprint, InsightResult result, int analysisMs) {
        return new AiInsight(
                fingerprint,
                truncate(result.summary(), MAX_SUMMARY_LENGTH),
                truncate(result.rootCause(), MAX_DETAIL_LENGTH),
                truncate(result.suggestedFix(), MAX_DETAIL_LENGTH),
                result.severity(),
                result.confidence(),
                result.model(),
                analysisMs,
                LocalDateTime.now(clock));
    }

    private static String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
