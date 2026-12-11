package com.epam.loganalyser.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicUpdate;

import java.time.LocalDateTime;

/**
 * All occurrences of one error type, identified by its fingerprint.
 *
 * <p>{@code @DynamicUpdate} makes each update write only the changed columns. Ingestion (counts) and the
 * background analysis (status) update the same row concurrently, and full-row updates would overwrite
 * each other's changes.
 */
@Entity
@DynamicUpdate
@Table(name = "error_group")
public class ErrorGroup {

    @Id
    private String fingerprint;

    @Column(nullable = false)
    private String appName;

    @Column(nullable = false)
    private String exceptionClass;

    @Column(nullable = false)
    private LocalDateTime firstSeen;

    @Column(nullable = false)
    private LocalDateTime lastSeen;

    @Column(nullable = false)
    private int occurrences;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private GroupStatus status;

    protected ErrorGroup() {
    }

    public ErrorGroup(String fingerprint, String appName, String exceptionClass, LocalDateTime seenAt) {
        this.fingerprint = fingerprint;
        this.appName = appName;
        this.exceptionClass = exceptionClass;
        this.firstSeen = seenAt;
        this.lastSeen = seenAt;
        this.occurrences = 1;
        this.status = GroupStatus.NEW;
    }

    public void recordOccurrence(LocalDateTime seenAt) {
        occurrences++;
        if (seenAt.isAfter(lastSeen)) {
            lastSeen = seenAt;
        }
    }

    public String getFingerprint() {
        return fingerprint;
    }

    public String getAppName() {
        return appName;
    }

    public String getExceptionClass() {
        return exceptionClass;
    }

    public LocalDateTime getFirstSeen() {
        return firstSeen;
    }

    public LocalDateTime getLastSeen() {
        return lastSeen;
    }

    public int getOccurrences() {
        return occurrences;
    }

    public GroupStatus getStatus() {
        return status;
    }

    public void setStatus(GroupStatus status) {
        this.status = status;
    }
}
