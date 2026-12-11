package com.epam.loganalyser.lib;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;

import java.time.Duration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Logback appender that captures ERROR events with an exception and sends them to the insights server
 * on a background thread. Other events are ignored, so normal logging is unchanged.
 *
 * <pre>{@code
 * <appender name="INSIGHT" class="com.epam.loganalyser.lib.InsightAppender">
 *     <serverUrl>http://localhost:8080</serverUrl>
 *     <appName>order-service</appName>
 * </appender>
 * }</pre>
 *
 * <p>Sending never blocks or fails the caller: when the queue is full the event is dropped.
 */
public class InsightAppender extends AppenderBase<ILoggingEvent> {

    static final String SENDER_THREAD_NAME = "log-insight-sender";

    private final PayloadMapper mapper = new PayloadMapper();

    private String serverUrl;
    private String appName = "unknown-app";
    private int queueSize = 500;
    private long timeoutMillis = 5000;

    private InsightSender sender;
    private ExecutorService executor;

    @Override
    public void start() {
        if (sender == null) {
            if (serverUrl == null || serverUrl.isBlank()) {
                addError("serverUrl is required for appender [" + name + "]");
                return;
            }
            sender = new HttpInsightSender(serverUrl, Duration.ofMillis(timeoutMillis));
        }
        executor = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueSize),
                runnable -> {
                    Thread thread = new Thread(runnable, SENDER_THREAD_NAME);
                    thread.setDaemon(true);
                    return thread;
                },
                new ThreadPoolExecutor.AbortPolicy());
        super.start();
    }

    @Override
    public void stop() {
        if (executor != null) {
            executor.shutdown();
            try {
                executor.awaitTermination(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        super.stop();
    }

    @Override
    protected void append(ILoggingEvent event) {
        if (!isCapturable(event)) {
            return;
        }
        ErrorEventPayload payload = mapper.map(event, appName);
        try {
            executor.execute(() -> send(payload));
        } catch (RejectedExecutionException e) {
            addWarn("Insight queue is full, dropping error event");
        }
    }

    static boolean isCapturable(ILoggingEvent event) {
        // Skip anything logged while sending, so a failing send cannot loop back into the appender
        return event.getLevel().isGreaterOrEqual(Level.ERROR)
                && event.getThrowableProxy() != null
                && !SENDER_THREAD_NAME.equals(event.getThreadName());
    }

    private void send(ErrorEventPayload payload) {
        try {
            sender.send(payload);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            addWarn("Could not send error event to insights server: " + e.getMessage());
        }
    }

    public void setServerUrl(String serverUrl) {
        this.serverUrl = serverUrl;
    }

    public void setAppName(String appName) {
        this.appName = appName;
    }

    public void setQueueSize(int queueSize) {
        this.queueSize = queueSize;
    }

    public void setTimeoutMillis(long timeoutMillis) {
        this.timeoutMillis = timeoutMillis;
    }

    void setSender(InsightSender sender) {
        this.sender = sender;
    }
}
