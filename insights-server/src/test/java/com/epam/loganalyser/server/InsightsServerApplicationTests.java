package com.epam.loganalyser.server;

import com.epam.loganalyser.server.domain.AiInsightRepository;
import com.epam.loganalyser.server.domain.ErrorEventRepository;
import com.epam.loganalyser.server.domain.ErrorGroupRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class InsightsServerApplicationTests {

    @Autowired
    private ErrorGroupRepository groupRepository;
    @Autowired
    private ErrorEventRepository eventRepository;
    @Autowired
    private AiInsightRepository insightRepository;

    @Test
    void loadsSeedData() {
        assertThat(groupRepository.count()).isEqualTo(8);
        assertThat(eventRepository.count()).isEqualTo(50);
        assertThat(insightRepository.count()).isEqualTo(4);
    }
}
