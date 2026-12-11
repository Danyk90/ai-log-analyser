package com.epam.loganalyser.server.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AiInsightRepository extends JpaRepository<AiInsight, Long> {

    Optional<AiInsight> findByFingerprint(String fingerprint);
}
