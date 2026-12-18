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
 * One call to a model: what it was for, what it cost and whether it worked. Failed calls are stored too.
 */
@Entity
@Table(name = "llm_call")
public class LlmCall {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LlmPurpose purpose;

    /** The error group the call was about, or {@code null} when it was not about one (for example a preview). */
    private String fingerprint;

    private String model;

    private String promptVersion;

    private Integer promptTokens;

    private Integer completionTokens;

    @Column(nullable = false)
    private int latencyMs;

    /** {@code null} when no prices are configured or the reply had no usage block. */
    @Column(precision = 10, scale = 6)
    private BigDecimal estimatedCostUsd;

    @Column(nullable = false)
    private boolean success;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    protected LlmCall() {
    }

    public LlmCall(LlmPurpose purpose, String fingerprint, String model, String promptVersion, Integer promptTokens,
                   Integer completionTokens, int latencyMs, BigDecimal estimatedCostUsd, boolean success,
                   LocalDateTime createdAt) {
        this.purpose = purpose;
        this.fingerprint = fingerprint;
        this.model = model;
        this.promptVersion = promptVersion;
        this.promptTokens = promptTokens;
        this.completionTokens = completionTokens;
        this.latencyMs = latencyMs;
        this.estimatedCostUsd = estimatedCostUsd;
        this.success = success;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public LlmPurpose getPurpose() {
        return purpose;
    }

    public String getFingerprint() {
        return fingerprint;
    }

    public String getModel() {
        return model;
    }

    public String getPromptVersion() {
        return promptVersion;
    }

    public Integer getPromptTokens() {
        return promptTokens;
    }

    public Integer getCompletionTokens() {
        return completionTokens;
    }

    /** Prompt plus completion tokens, or {@code null} if the reply reported neither. */
    public Integer getTotalTokens() {
        if (promptTokens == null && completionTokens == null) {
            return null;
        }
        return (promptTokens == null ? 0 : promptTokens) + (completionTokens == null ? 0 : completionTokens);
    }

    public int getLatencyMs() {
        return latencyMs;
    }

    public BigDecimal getEstimatedCostUsd() {
        return estimatedCostUsd;
    }

    public boolean isSuccess() {
        return success;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
