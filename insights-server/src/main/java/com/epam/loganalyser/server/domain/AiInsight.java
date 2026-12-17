package com.epam.loganalyser.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * The AI explanation of an error group.
 */
@Entity
@Table(name = "ai_insight")
public class AiInsight {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String fingerprint;

    @Column(nullable = false)
    private String summary;

    @Column(nullable = false)
    private String rootCause;

    @Column(nullable = false)
    private String suggestedFix;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Severity severity;

    @Column(precision = 3, scale = 2)
    private BigDecimal confidence;

    private String model;

    private Integer analysisMs;

    /** How many sensitive values were masked in the prompt before it was sent to the AI. */
    @Column(nullable = false)
    private int maskedValues;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    protected AiInsight() {
    }

    public AiInsight(String fingerprint, String summary, String rootCause, String suggestedFix, Severity severity,
                     BigDecimal confidence, String model, Integer analysisMs, int maskedValues,
                     LocalDateTime createdAt) {
        this.fingerprint = fingerprint;
        this.summary = summary;
        this.rootCause = rootCause;
        this.suggestedFix = suggestedFix;
        this.severity = severity;
        this.confidence = confidence;
        this.model = model;
        this.analysisMs = analysisMs;
        this.maskedValues = maskedValues;
        this.createdAt = createdAt;
    }

    /**
     * Replaces this insight with the result of a new analysis. {@code createdAt} becomes the time of that analysis.
     */
    public void update(String summary, String rootCause, String suggestedFix, Severity severity,
                       BigDecimal confidence, String model, Integer analysisMs, int maskedValues,
                       LocalDateTime createdAt) {
        this.summary = summary;
        this.rootCause = rootCause;
        this.suggestedFix = suggestedFix;
        this.severity = severity;
        this.confidence = confidence;
        this.model = model;
        this.analysisMs = analysisMs;
        this.maskedValues = maskedValues;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public String getFingerprint() {
        return fingerprint;
    }

    public String getSummary() {
        return summary;
    }

    public String getRootCause() {
        return rootCause;
    }

    public String getSuggestedFix() {
        return suggestedFix;
    }

    public Severity getSeverity() {
        return severity;
    }

    public BigDecimal getConfidence() {
        return confidence;
    }

    public String getModel() {
        return model;
    }

    public Integer getAnalysisMs() {
        return analysisMs;
    }

    public int getMaskedValues() {
        return maskedValues;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
