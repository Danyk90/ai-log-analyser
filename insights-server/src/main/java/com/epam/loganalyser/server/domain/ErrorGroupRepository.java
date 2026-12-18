package com.epam.loganalyser.server.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ErrorGroupRepository extends JpaRepository<ErrorGroup, String> {

    List<ErrorGroup> findAllByOrderByLastSeenDesc();

    List<ErrorGroup> findTop50ByExceptionClassOrderByLastSeenDesc(String exceptionClass);

    /** Number of error events received across all groups. */
    @Query("select coalesce(sum(g.occurrences), 0L) from ErrorGroup g")
    long sumOccurrences();
}
