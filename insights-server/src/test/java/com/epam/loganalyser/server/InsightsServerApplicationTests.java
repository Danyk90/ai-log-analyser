package com.epam.loganalyser.server;

import com.epam.loganalyser.server.ai.stub.StubInsightClient;
import com.epam.loganalyser.server.domain.AiInsightRepository;
import com.epam.loganalyser.server.domain.ErrorEventRepository;
import com.epam.loganalyser.server.domain.ErrorGroupRepository;
import com.epam.loganalyser.server.domain.GroupStatus;
import com.epam.loganalyser.server.ingest.ErrorEventRequest;
import com.epam.loganalyser.server.ingest.ErrorIngestionService;
import com.epam.loganalyser.server.ingest.IngestResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest
@DirtiesContext
class InsightsServerApplicationTests {

    @Autowired
    private ErrorGroupRepository groupRepository;
    @Autowired
    private ErrorEventRepository eventRepository;
    @Autowired
    private AiInsightRepository insightRepository;
    @Autowired
    private ErrorIngestionService ingestionService;

    @Test
    void loadsSeedData() {
        assertThat(groupRepository.count()).isGreaterThanOrEqualTo(8);
        assertThat(eventRepository.count()).isGreaterThanOrEqualTo(50);
        assertThat(insightRepository.findByFingerprint("2ddd0d490ceff7d9")).isPresent();
    }

    @Test
    void newErrorIsAnalysedInTheBackgroundAndRepeatsAreCounted() {
        ErrorEventRequest request = new ErrorEventRequest("demo-app", "BugController",
                Instant.parse("2026-12-11T10:00:00Z"), "ERROR", "Checkout failed",
                "java.lang.NullPointerException",
                "java.lang.NullPointerException: cart is null\n\tat com.demo.BugController.npe(BugController.java:20)",
                null, null);

        IngestResult first = ingestionService.ingest(request);
        IngestResult second = ingestionService.ingest(request);

        assertThat(first.newGroup()).isTrue();
        assertThat(second.newGroup()).isFalse();
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertThat(groupRepository.findById(first.fingerprint()).orElseThrow().getStatus())
                        .isEqualTo(GroupStatus.ANALYZED));
        assertThat(groupRepository.findById(first.fingerprint()).orElseThrow().getOccurrences()).isEqualTo(2);
        assertThat(insightRepository.findByFingerprint(first.fingerprint()).orElseThrow().getModel())
                .isEqualTo(StubInsightClient.MODEL);
    }
}
