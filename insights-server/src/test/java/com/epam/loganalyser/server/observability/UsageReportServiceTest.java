package com.epam.loganalyser.server.observability;

import com.epam.loganalyser.server.ai.AiProperties;
import com.epam.loganalyser.server.domain.ErrorGroupRepository;
import com.epam.loganalyser.server.domain.LlmCallRepository;
import com.epam.loganalyser.server.domain.LlmPurpose;
import com.epam.loganalyser.server.domain.LlmUsageByDay;
import com.epam.loganalyser.server.domain.LlmUsageByPurpose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UsageReportServiceTest {

    @Mock
    private LlmCallRepository callRepository;
    @Mock
    private ErrorGroupRepository groupRepository;

    @Test
    void combinesUsageWithErrorCountsForTheLastFourteenDays() {
        LlmUsageByPurpose analysis = new LlmUsageByPurpose(LlmPurpose.ANALYSIS, 8, 0, 4000, 800, null, 900);
        LlmUsageByDay today = new LlmUsageByDay(LocalDate.of(2026, 12, 17), 8, 4000, 800, null);
        when(callRepository.summarizeByPurpose()).thenReturn(List.of(analysis));
        when(callRepository.summarizeByDaySince(LocalDateTime.of(2026, 12, 4, 0, 0))).thenReturn(List.of(today));
        when(callRepository.countByPurpose(LlmPurpose.ANALYSIS)).thenReturn(8L);
        when(groupRepository.sumOccurrences()).thenReturn(58L);
        UsageReportService service = new UsageReportService(callRepository, groupRepository,
                new CostEstimator(new AiProperties(null, null, null)),
                Clock.fixed(Instant.parse("2026-12-17T10:00:00Z"), ZoneOffset.UTC));

        UsageReport report = service.report();

        assertThat(report.byPurpose()).containsExactly(analysis);
        assertThat(report.byDay()).containsExactly(today);
        assertThat(report.errorOccurrences()).isEqualTo(58);
        assertThat(report.analysisCalls()).isEqualTo(8);
        assertThat(report.callsSavedByGrouping()).isEqualTo(50);
        assertThat(report.costConfigured()).isFalse();
    }
}
