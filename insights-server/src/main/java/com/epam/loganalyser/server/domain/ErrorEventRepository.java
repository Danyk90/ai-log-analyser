package com.epam.loganalyser.server.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ErrorEventRepository extends JpaRepository<ErrorEvent, Long> {

    List<ErrorEvent> findTop10ByFingerprintOrderByOccurredAtDesc(String fingerprint);

    Optional<ErrorEvent> findFirstByFingerprintOrderByOccurredAtDesc(String fingerprint);
}
