package com.epam.loganalyser.server.live;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Server-Sent Events settings for the live dashboard.
 *
 * @param maxSubscribers    open streams at most; further browsers get 503 and retry
 * @param streamTimeout     how long one stream stays open; the browser then reconnects on its own
 * @param heartbeatInterval how often a comment is sent, so proxies keep the connection and dead clients are found
 * @param reconnectDelay    how long the browser waits before reconnecting after the stream drops
 */
@ConfigurationProperties(prefix = "insight.live")
public record LiveUpdateProperties(Integer maxSubscribers, Duration streamTimeout, Duration heartbeatInterval,
                                   Duration reconnectDelay) {

    public LiveUpdateProperties {
        if (maxSubscribers == null) {
            maxSubscribers = 100;
        }
        if (streamTimeout == null) {
            streamTimeout = Duration.ofMinutes(30);
        }
        if (heartbeatInterval == null) {
            heartbeatInterval = Duration.ofSeconds(20);
        }
        if (reconnectDelay == null) {
            reconnectDelay = Duration.ofSeconds(3);
        }
        if (maxSubscribers < 1) {
            throw new IllegalArgumentException("insight.live.max-subscribers must be positive");
        }
    }
}
