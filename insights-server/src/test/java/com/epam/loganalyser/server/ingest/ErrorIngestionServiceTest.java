package com.epam.loganalyser.server.ingest;

import com.epam.loganalyser.server.domain.ErrorEvent;
import com.epam.loganalyser.server.domain.ErrorEventRepository;
import com.epam.loganalyser.server.domain.ErrorGroup;
import com.epam.loganalyser.server.domain.ErrorGroupChangedEvent;
import com.epam.loganalyser.server.domain.ErrorGroupRepository;
import com.epam.loganalyser.server.domain.GroupStatus;
import com.epam.loganalyser.server.fingerprint.Fingerprinter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErrorIngestionServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");

    @Mock
    private ErrorGroupRepository groupRepository;
    @Mock
    private ErrorEventRepository eventRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private TransactionTemplate transactionTemplate;

    private final Fingerprinter fingerprinter = new Fingerprinter();
    private ErrorIngestionService service;

    @BeforeEach
    void setUp() {
        when(transactionTemplate.execute(any())).thenAnswer(
                invocation -> invocation.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
        service = new ErrorIngestionService(groupRepository, eventRepository, fingerprinter, eventPublisher,
                transactionTemplate, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void newFingerprintCreatesGroupAndTriggersAnalysis() {
        ErrorEventRequest request = request(Instant.parse("2026-12-11T09:30:00Z"));
        String fingerprint = fingerprintOf(request);
        when(groupRepository.findById(fingerprint)).thenReturn(Optional.empty());

        IngestResult result = service.ingest(request);

        assertThat(result).isEqualTo(new IngestResult(fingerprint, true));
        ArgumentCaptor<ErrorGroup> group = ArgumentCaptor.forClass(ErrorGroup.class);
        verify(groupRepository).save(group.capture());
        assertThat(group.getValue().getStatus()).isEqualTo(GroupStatus.NEW);
        assertThat(group.getValue().getOccurrences()).isEqualTo(1);
        verify(eventRepository).save(any(ErrorEvent.class));
        verify(eventPublisher).publishEvent(new NewErrorGroupEvent(fingerprint));
    }

    @Test
    void knownFingerprintIncrementsCountWithoutAnalysis() {
        ErrorEventRequest request = request(Instant.parse("2026-12-11T09:30:00Z"));
        String fingerprint = fingerprintOf(request);
        ErrorGroup existing = new ErrorGroup(fingerprint, "order-service", "java.lang.NullPointerException",
                LocalDateTime.of(2026, 12, 10, 8, 0));
        when(groupRepository.findById(fingerprint)).thenReturn(Optional.of(existing));

        IngestResult result = service.ingest(request);

        assertThat(result.newGroup()).isFalse();
        assertThat(existing.getOccurrences()).isEqualTo(2);
        assertThat(existing.getLastSeen()).isEqualTo(LocalDateTime.of(2026, 12, 11, 9, 30));
        verify(groupRepository, never()).save(any());
        verify(eventRepository).save(any(ErrorEvent.class));
        verify(eventPublisher).publishEvent(
                new ErrorGroupChangedEvent(fingerprint, ErrorGroupChangedEvent.Change.OCCURRENCE));
        verify(eventPublisher, never()).publishEvent(any(NewErrorGroupEvent.class));
    }

    @Test
    void storesEventWithDefaultsAndTruncatedFields() {
        ErrorEventRequest request = new ErrorEventRequest("order-service", "CheckoutService", null, null, null,
                "java.lang.NullPointerException", "x".repeat(20_000), null, null);
        when(groupRepository.findById(any())).thenReturn(Optional.empty());

        service.ingest(request);

        ArgumentCaptor<ErrorEvent> event = ArgumentCaptor.forClass(ErrorEvent.class);
        verify(eventRepository).save(event.capture());
        assertThat(event.getValue().getOccurredAt()).isEqualTo(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC));
        assertThat(event.getValue().getLogLevel()).isEqualTo("ERROR");
        assertThat(event.getValue().getMessage()).isEmpty();
        assertThat(event.getValue().getStackTrace()).hasSize(ErrorIngestionService.MAX_STACK_TRACE_LENGTH);
    }

    private String fingerprintOf(ErrorEventRequest request) {
        return fingerprinter.fingerprint(request.appName(), request.exceptionClass(), request.stackTrace());
    }

    private static ErrorEventRequest request(Instant occurredAt) {
        return new ErrorEventRequest("order-service", "CheckoutService", occurredAt, "ERROR", "Checkout failed",
                "java.lang.NullPointerException",
                "java.lang.NullPointerException\n\tat com.shop.CheckoutService.checkout(CheckoutService.java:42)",
                null, null);
    }
}
