package com.epam.loganalyser.server.config;

import com.epam.loganalyser.server.ai.AiProperties;
import com.epam.loganalyser.server.ask.AskProperties;
import com.epam.loganalyser.server.live.LiveUpdateProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;

@Configuration
@EnableAsync
@EnableScheduling
@EnableConfigurationProperties({AiProperties.class, AskProperties.class, LiveUpdateProperties.class})
public class AppConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
