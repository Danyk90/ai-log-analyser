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
import com.epam.loganalyser.server.domain.ErrorGroupNotFoundException;
import com.epam.loganalyser.server.domain.ErrorGroupRepository;
import com.epam.loganalyser.server.domain.GroupStatus;
import com.epam.loganalyser.server.domain.Severity;
import com.epam.loganalyser.server.ingest.NewErrorGroupEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalysisServiceTest {

    private static final String FINGERPRINT = "0123456789abcdef";

    @Mock
    private InsightClient insightClient;
    @Mock
    private ErrorGroupRepository groupRepository;
    @Mock
    private ErrorEventRepository eventRepository;
    @Mock
    private AiInsightRepository insightRepository;
    @Mock
    private TransactionTemplate transactionTemplate;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private ErrorGroup group;
    private AnalysisService service;

    @BeforeEach
    void setUp() {
        lenient().doAnswer(invocation -> {
            invocation.<Consumer<Object>>getArgument(0).accept(null);
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
        group = new ErrorGroup(FINGERPRINT, "order-service", "java.lang.NullPointerException",
                LocalDateTime.of(2026, 12, 11, 9, 0));
        service = new AnalysisService(insightClient, groupRepository, eventRepository, insightRepository,
                transactionTemplate, eventPublisher, Clock.fixed(Instant.parse("2026-12-11T10:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void storesInsightAndMarksGroupAnalyzed() {
        givenGroupWithEvent();
        when(insightClient.explain(any())).thenReturn(new InsightResult("Summary", "Root cause", "Fix",
                Severity.HIGH, new BigDecimal("0.80"), "gpt-test", 3));
        when(insightRepository.findByFingerprint(FINGERPRINT)).thenReturn(Optional.empty());

        AnalysisOutcome outcome = service.analyze(FINGERPRINT);

        assertThat(outcome).isEqualTo(AnalysisOutcome.ANALYZED);
        ArgumentCaptor<AiInsight> insight = ArgumentCaptor.forClass(AiInsight.class);
        verify(insightRepository).save(insight.capture());
        assertThat(insight.getValue().getFingerprint()).isEqualTo(FINGERPRINT);
        assertThat(insight.getValue().getSeverity()).isEqualTo(Severity.HIGH);
        assertThat(insight.getValue().getModel()).isEqualTo("gpt-test");
        assertThat(insight.getValue().getAnalysisMs()).isZero();
        assertThat(insight.getValue().getMaskedValues()).isEqualTo(3);
        assertThat(group.getStatus()).isEqualTo(GroupStatus.ANALYZED);
    }

    @Test
    void sendsLatestEventToTheAiLabelledWithTheFingerprint() {
        givenGroupWithEvent();
        when(insightClient.explain(any())).thenReturn(new InsightResult("s", "r", "f", Severity.LOW, null, "m", 0));
        when(insightRepository.findByFingerprint(FINGERPRINT)).thenReturn(Optional.empty());

        service.analyze(FINGERPRINT);

        ArgumentCaptor<ErrorContext> context = ArgumentCaptor.forClass(ErrorContext.class);
        verify(insightClient).explain(context.capture());
        assertThat(context.getValue()).isEqualTo(new ErrorContext("order-service",
                "java.lang.NullPointerException", "Checkout failed", "java.lang.NullPointerException: boom",
                FINGERPRINT));
    }

    @Test
    void marksGroupFailedWhenAiFails() {
        givenGroupWithEvent();
        when(insightClient.explain(any())).thenThrow(new InsightException("DIAL returned HTTP 503"));

        AnalysisOutcome outcome = service.analyze(FINGERPRINT);

        assertThat(outcome).isEqualTo(AnalysisOutcome.FAILED);
        assertThat(group.getStatus()).isEqualTo(GroupStatus.ANALYSIS_FAILED);
        verify(insightRepository, never()).save(any());
    }

    @Test
    void updatesExistingInsightInPlace() {
        givenGroupWithEvent();
        AiInsight existing = new AiInsight(FINGERPRINT, "Old summary", "Old cause", "Old fix", Severity.LOW,
                new BigDecimal("0.20"), "old-model", 100, 5, LocalDateTime.of(2026, 12, 10, 9, 0));
        when(insightRepository.findByFingerprint(FINGERPRINT)).thenReturn(Optional.of(existing));
        when(insightClient.explain(any())).thenReturn(new InsightResult("New summary", "New cause", "New fix",
                Severity.CRITICAL, new BigDecimal("0.90"), "gpt-test", 1));

        AnalysisOutcome outcome = service.analyze(FINGERPRINT);

        assertThat(outcome).isEqualTo(AnalysisOutcome.ANALYZED);
        verify(insightRepository, never()).save(any());
        verify(insightRepository, never()).delete(any());
        assertThat(existing.getSummary()).isEqualTo("New summary");
        assertThat(existing.getSeverity()).isEqualTo(Severity.CRITICAL);
        assertThat(existing.getModel()).isEqualTo("gpt-test");
        assertThat(existing.getMaskedValues()).isEqualTo(1);
        assertThat(existing.getCreatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 11, 10, 0));
        assertThat(group.getStatus()).isEqualTo(GroupStatus.ANALYZED);
    }

    @Test
    void unexpectedErrorsPropagateAndLeaveStatusUnchanged() {
        givenGroupWithEvent();
        when(insightClient.explain(any())).thenThrow(new IllegalStateException("bug"));

        assertThatThrownBy(() -> service.analyze(FINGERPRINT)).isInstanceOf(IllegalStateException.class);
        assertThat(group.getStatus()).isEqualTo(GroupStatus.NEW);
    }

    @Test
    void newErrorGroupEventTriggersAnalysis() {
        givenGroupWithEvent();
        when(insightClient.explain(any())).thenReturn(new InsightResult("s", "r", "f", Severity.LOW, null, "m", 0));
        when(insightRepository.findByFingerprint(FINGERPRINT)).thenReturn(Optional.empty());

        service.onNewErrorGroup(new NewErrorGroupEvent(FINGERPRINT));

        verify(insightClient).explain(any());
    }

    @Test
    void rejectsUnknownGroup() {
        when(groupRepository.findById(FINGERPRINT)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.analyze(FINGERPRINT)).isInstanceOf(ErrorGroupNotFoundException.class);
        verify(insightClient, never()).explain(any());
    }

    private void givenGroupWithEvent() {
        when(groupRepository.findById(FINGERPRINT)).thenReturn(Optional.of(group));
        when(eventRepository.findFirstByFingerprintOrderByOccurredAtDesc(FINGERPRINT)).thenReturn(Optional.of(
                new ErrorEvent("order-service", "CheckoutService", LocalDateTime.of(2026, 12, 11, 9, 0), "ERROR",
                        null, null, "Checkout failed", "java.lang.NullPointerException",
                        "java.lang.NullPointerException: boom", FINGERPRINT)));
    }
}
