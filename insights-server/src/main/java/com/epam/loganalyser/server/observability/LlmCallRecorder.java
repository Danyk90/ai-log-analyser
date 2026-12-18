package com.epam.loganalyser.server.observability;

import com.epam.loganalyser.server.domain.LlmCall;
import com.epam.loganalyser.server.domain.LlmCallRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Stores one {@code llm_call} row per model call, successful or not.
 *
 * <p>Recording never breaks the feature that made the call: a failure to store is logged and swallowed. Each row
 * is written in its own transaction, so it survives a rollback of the caller's transaction.
 */
@Component
public class LlmCallRecorder {

    private static final Logger log = LoggerFactory.getLogger(LlmCallRecorder.class);

    /** Matches {@code llm_call.model VARCHAR(100)}. */
    static final int MAX_MODEL_LENGTH = 100;

    private final LlmCallRepository repository;
    private final CostEstimator costEstimator;
    private final TransactionTemplate newTransaction;
    private final Clock clock;

    public LlmCallRecorder(LlmCallRepository repository, CostEstimator costEstimator,
                           PlatformTransactionManager transactionManager, Clock clock) {
        this.repository = repository;
        this.costEstimator = costEstimator;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    public void record(LlmCallMetrics metrics) {
        LlmCall call = new LlmCall(
                metrics.purpose(),
                metrics.fingerprint(),
                truncate(metrics.model()),
                metrics.promptVersion(),
                metrics.usage().promptTokens(),
                metrics.usage().completionTokens(),
                (int) Math.min(Integer.MAX_VALUE, Math.max(0, metrics.latencyMs())),
                costEstimator.estimate(metrics.usage()),
                metrics.success(),
                LocalDateTime.now(clock));
        try {
            newTransaction.executeWithoutResult(status -> repository.save(call));
        } catch (RuntimeException e) {
            log.warn("Could not record {} model call for {}: {}", metrics.purpose(), metrics.fingerprint(),
                    e.getMessage(), e);
        }
    }

    private static String truncate(String model) {
        return model == null || model.length() <= MAX_MODEL_LENGTH ? model : model.substring(0, MAX_MODEL_LENGTH);
    }
}
