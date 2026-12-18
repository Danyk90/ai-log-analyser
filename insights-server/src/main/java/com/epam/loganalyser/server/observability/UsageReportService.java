package com.epam.loganalyser.server.observability;

import com.epam.loganalyser.server.domain.ErrorGroupRepository;
import com.epam.loganalyser.server.domain.LlmCallRepository;
import com.epam.loganalyser.server.domain.LlmPurpose;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;

/**
 * Builds the usage report from recorded model calls.
 */
@Service
public class UsageReportService {

    /** Days shown in the daily breakdown, including today. */
    public static final int DAYS = 14;

    private final LlmCallRepository callRepository;
    private final ErrorGroupRepository groupRepository;
    private final CostEstimator costEstimator;
    private final Clock clock;

    public UsageReportService(LlmCallRepository callRepository, ErrorGroupRepository groupRepository,
                              CostEstimator costEstimator, Clock clock) {
        this.callRepository = callRepository;
        this.groupRepository = groupRepository;
        this.costEstimator = costEstimator;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public UsageReport report() {
        LocalDate firstDay = LocalDate.now(clock).minusDays(DAYS - 1);
        return new UsageReport(
                callRepository.summarizeByPurpose(),
                callRepository.summarizeByDaySince(firstDay.atStartOfDay()),
                groupRepository.sumOccurrences(),
                callRepository.countByPurpose(LlmPurpose.ANALYSIS),
                costEstimator.isConfigured());
    }
}
