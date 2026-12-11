package com.epam.loganalyser.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * One captured error occurrence.
 */
@Entity
@Table(name = "error_event")
public class ErrorEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String appName;

    private String component;

    @Column(nullable = false)
    private LocalDateTime occurredAt;

    @Column(nullable = false)
    private String logLevel;

    private String correlationId;

    private String userId;

    @Column(nullable = false)
    private String message;

    @Column(nullable = false)
    private String exceptionClass;

    @Column(nullable = false)
    private String stackTrace;

    @Column(nullable = false)
    private String fingerprint;

    protected ErrorEvent() {
    }

    public ErrorEvent(String appName, String component, LocalDateTime occurredAt, String logLevel,
                      String correlationId, String userId, String message, String exceptionClass,
                      String stackTrace, String fingerprint) {
        this.appName = appName;
        this.component = component;
        this.occurredAt = occurredAt;
        this.logLevel = logLevel;
        this.correlationId = correlationId;
        this.userId = userId;
        this.message = message;
        this.exceptionClass = exceptionClass;
        this.stackTrace = stackTrace;
        this.fingerprint = fingerprint;
    }

    public Long getId() {
        return id;
    }

    public String getAppName() {
        return appName;
    }

    public String getComponent() {
        return component;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }

    public String getLogLevel() {
        return logLevel;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public String getUserId() {
        return userId;
    }

    public String getMessage() {
        return message;
    }

    public String getExceptionClass() {
        return exceptionClass;
    }

    public String getStackTrace() {
        return stackTrace;
    }

    public String getFingerprint() {
        return fingerprint;
    }
}
