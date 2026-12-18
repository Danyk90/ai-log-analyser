package com.epam.loganalyser.server.ingest;

import com.epam.loganalyser.server.domain.ErrorEvent;
import com.epam.loganalyser.server.domain.ErrorEventRepository;
import com.epam.loganalyser.server.domain.ErrorGroup;
import com.epam.loganalyser.server.domain.ErrorGroupChangedEvent;
import com.epam.loganalyser.server.domain.ErrorGroupRepository;
import com.epam.loganalyser.server.fingerprint.Fingerprinter;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

/**
 * Stores captured errors and groups them by fingerprint. Only a new fingerprint triggers AI analysis.
 */
@Service
public class ErrorIngestionService {

    static final int MAX_MESSAGE_LENGTH = 1000;
    static final int MAX_STACK_TRACE_LENGTH = 10000;

    private final ErrorGroupRepository groupRepository;
    private final ErrorEventRepository eventRepository;
    private final Fingerprinter fingerprinter;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public ErrorIngestionService(ErrorGroupRepository groupRepository, ErrorEventRepository eventRepository,
                                 Fingerprinter fingerprinter, ApplicationEventPublisher eventPublisher,
                                 TransactionTemplate transactionTemplate, Clock clock) {
        this.groupRepository = groupRepository;
        this.eventRepository = eventRepository;
        this.fingerprinter = fingerprinter;
        this.eventPublisher = eventPublisher;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    /**
     * Synchronized so two first occurrences of the same error cannot both create its group.
     * Enough for a single-instance POC; a shared database would need an upsert instead.
     *
     * <p>Uses {@link TransactionTemplate} rather than {@code @Transactional} on purpose: the lock must cover
     * the commit, and the event must be published only after it, so the analysis sees the stored data.
     */
    public synchronized IngestResult ingest(ErrorEventRequest request) {
        String fingerprint = fingerprinter.fingerprint(request.appName(), request.exceptionClass(), request.stackTrace());
        LocalDateTime occurredAt = toUtc(request.occurredAt());

        boolean newGroup = Boolean.TRUE.equals(transactionTemplate.execute(status -> {
            Optional<ErrorGroup> existing = groupRepository.findById(fingerprint);
            existing.ifPresentOrElse(
                    group -> group.recordOccurrence(occurredAt),
                    () -> groupRepository.save(
                            new ErrorGroup(fingerprint, request.appName(), request.exceptionClass(), occurredAt)));
            eventRepository.save(toEvent(request, fingerprint, occurredAt));
            return existing.isEmpty();
        }));

        // Published after commit, so the analysis and the live dashboard see the stored group and event
        eventPublisher.publishEvent(new ErrorGroupChangedEvent(fingerprint,
                newGroup ? ErrorGroupChangedEvent.Change.NEW_GROUP : ErrorGroupChangedEvent.Change.OCCURRENCE));
        if (newGroup) {
            eventPublisher.publishEvent(new NewErrorGroupEvent(fingerprint));
        }
        return new IngestResult(fingerprint, newGroup);
    }

    private ErrorEvent toEvent(ErrorEventRequest request, String fingerprint, LocalDateTime occurredAt) {
        return new ErrorEvent(
                request.appName(),
                request.component(),
                occurredAt,
                request.level() == null ? "ERROR" : request.level(),
                request.correlationId(),
                request.userId(),
                truncate(request.message() == null ? "" : request.message(), MAX_MESSAGE_LENGTH),
                request.exceptionClass(),
                truncate(request.stackTrace(), MAX_STACK_TRACE_LENGTH),
                fingerprint);
    }

    private LocalDateTime toUtc(Instant instant) {
        return LocalDateTime.ofInstant(instant == null ? clock.instant() : instant, ZoneOffset.UTC);
    }

    private static String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
