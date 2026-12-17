package com.epam.loganalyser.server.observability;

import com.epam.loganalyser.server.ai.AiProperties;
import com.epam.loganalyser.server.ai.TokenUsage;
import com.epam.loganalyser.server.domain.LlmCall;
import com.epam.loganalyser.server.domain.LlmCallRepository;
import com.epam.loganalyser.server.domain.LlmPurpose;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LlmCallRecorderTest {

    @Mock
    private LlmCallRepository repository;

    private LlmCallRecorder recorder;

    @BeforeEach
    void setUp() {
        CostEstimator costEstimator = new CostEstimator(new AiProperties("dial", null,
                new AiProperties.Pricing(new BigDecimal("0.001"), new BigDecimal("0.002"))));
        recorder = new LlmCallRecorder(repository, costEstimator, new NoOpTransactionManager(),
                Clock.fixed(Instant.parse("2026-12-17T10:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void storesUsageWithCostAndTime() {
        recorder.record(new LlmCallMetrics(LlmPurpose.ANALYSIS, "0123456789abcdef", "gpt-test", "insight-v2",
                new TokenUsage(1000, 500), 1234, true));

        LlmCall call = saved();
        assertThat(call.getPurpose()).isEqualTo(LlmPurpose.ANALYSIS);
        assertThat(call.getFingerprint()).isEqualTo("0123456789abcdef");
        assertThat(call.getModel()).isEqualTo("gpt-test");
        assertThat(call.getPromptVersion()).isEqualTo("insight-v2");
        assertThat(call.getPromptTokens()).isEqualTo(1000);
        assertThat(call.getCompletionTokens()).isEqualTo(500);
        assertThat(call.getTotalTokens()).isEqualTo(1500);
        assertThat(call.getLatencyMs()).isEqualTo(1234);
        assertThat(call.getEstimatedCostUsd()).isEqualByComparingTo("0.002");
        assertThat(call.isSuccess()).isTrue();
        assertThat(call.getCreatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 17, 10, 0));
    }

    @Test
    void storesFailedCallsWithoutUsage() {
        recorder.record(new LlmCallMetrics(LlmPurpose.ANALYSIS, null, "gpt-test", null, null, 50, false));

        LlmCall call = saved();
        assertThat(call.isSuccess()).isFalse();
        assertThat(call.getPromptTokens()).isNull();
        assertThat(call.getTotalTokens()).isNull();
        assertThat(call.getEstimatedCostUsd()).isNull();
    }

    @Test
    void truncatesLongModelNames() {
        recorder.record(new LlmCallMetrics(LlmPurpose.ANALYSIS, null, "m".repeat(150), null, null, 1, true));

        assertThat(saved().getModel()).hasSize(LlmCallRecorder.MAX_MODEL_LENGTH);
    }

    @Test
    void neverBreaksTheCallerWhenStoringFails() {
        when(repository.save(any())).thenThrow(new DataIntegrityViolationException("db down"));

        assertThatCode(() -> recorder.record(new LlmCallMetrics(LlmPurpose.ANALYSIS, null, "gpt-test", null,
                TokenUsage.UNKNOWN, 1, true))).doesNotThrowAnyException();
    }

    private LlmCall saved() {
        ArgumentCaptor<LlmCall> call = ArgumentCaptor.forClass(LlmCall.class);
        verify(repository).save(call.capture());
        return call.getValue();
    }

    /** Runs the callback without a real transaction. */
    private static final class NoOpTransactionManager extends AbstractPlatformTransactionManager {

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, org.springframework.transaction.TransactionDefinition definition) {
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
        }
    }
}
