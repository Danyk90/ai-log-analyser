package com.epam.loganalyser.server.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface LlmCallRepository extends JpaRepository<LlmCall, Long> {

    Optional<LlmCall> findFirstByFingerprintAndPurposeAndSuccessTrueOrderByCreatedAtDesc(
            String fingerprint, LlmPurpose purpose);

    long countByPurpose(LlmPurpose purpose);

    @Query("""
            select new com.epam.loganalyser.server.domain.LlmUsageByPurpose(
                c.purpose,
                count(c),
                coalesce(sum(case when c.success = false then 1L else 0L end), 0L),
                coalesce(sum(c.promptTokens), 0L),
                coalesce(sum(c.completionTokens), 0L),
                sum(c.estimatedCostUsd),
                coalesce(avg(c.latencyMs), 0.0))
            from LlmCall c
            group by c.purpose
            order by c.purpose
            """)
    List<LlmUsageByPurpose> summarizeByPurpose();

    @Query("""
            select new com.epam.loganalyser.server.domain.LlmUsageByDay(
                cast(c.createdAt as LocalDate),
                count(c),
                coalesce(sum(c.promptTokens), 0L),
                coalesce(sum(c.completionTokens), 0L),
                sum(c.estimatedCostUsd))
            from LlmCall c
            where c.createdAt >= :since
            group by cast(c.createdAt as LocalDate)
            order by cast(c.createdAt as LocalDate) desc
            """)
    List<LlmUsageByDay> summarizeByDaySince(@Param("since") LocalDateTime since);
}
