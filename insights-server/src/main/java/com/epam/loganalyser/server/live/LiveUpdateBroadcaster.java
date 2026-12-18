package com.epam.loganalyser.server.live;

import com.epam.loganalyser.server.domain.ErrorGroupChangedEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * Pushes error group changes to every open dashboard over Server-Sent Events.
 *
 * <p>Sending happens on one dedicated thread, so a slow browser never holds up ingestion or analysis, which
 * publish the events. A stream that fails to receive is dropped; the browser's {@code EventSource} reconnects.
 */
@Component
public class LiveUpdateBroadcaster implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(LiveUpdateBroadcaster.class);

    static final String CONNECTED_EVENT = "connected";
    static final String ERROR_GROUP_EVENT = "error-group";

    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();
    private final AtomicLong eventIds = new AtomicLong();
    private final LiveUpdateProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final Supplier<SseEmitter> emitterFactory;
    private final ExecutorService sender;

    @Autowired
    public LiveUpdateBroadcaster(LiveUpdateProperties properties, ObjectMapper objectMapper, Clock clock) {
        this(properties, objectMapper, clock, () -> new SseEmitter(properties.streamTimeout().toMillis()),
                Executors.newSingleThreadExecutor(runnable -> {
                    Thread thread = new Thread(runnable, "live-updates");
                    thread.setDaemon(true);
                    return thread;
                }));
    }

    LiveUpdateBroadcaster(LiveUpdateProperties properties, ObjectMapper objectMapper, Clock clock,
                          Supplier<SseEmitter> emitterFactory, ExecutorService sender) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.emitterFactory = emitterFactory;
        this.sender = sender;
    }

    /**
     * Opens a stream for one browser.
     *
     * @return empty if {@link LiveUpdateProperties#maxSubscribers()} streams are already open
     */
    public Optional<SseEmitter> subscribe() {
        SseEmitter emitter;
        synchronized (emitters) {
            if (emitters.size() >= properties.maxSubscribers()) {
                return Optional.empty();
            }
            emitter = emitterFactory.get();
            emitters.add(emitter);
        }
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> {
            emitters.remove(emitter);
            emitter.complete();
        });
        emitter.onError(error -> emitters.remove(emitter));
        try {
            emitter.send(SseEmitter.event()
                    .name(CONNECTED_EVENT)
                    .reconnectTime(properties.reconnectDelay().toMillis())
                    .data("{}"));
        } catch (IOException | IllegalStateException e) {
            drop(emitter, e);
            return Optional.empty();
        }
        return Optional.of(emitter);
    }

    public int subscriberCount() {
        return emitters.size();
    }

    @EventListener
    public void onErrorGroupChanged(ErrorGroupChangedEvent event) {
        String json = toJson(new LiveUpdate(event.fingerprint(), event.change().name(), clock.instant()));
        long id = eventIds.incrementAndGet();
        broadcast(() -> SseEmitter.event().id(Long.toString(id)).name(ERROR_GROUP_EVENT).data(json));
    }

    /** A comment line: invisible to the page, but it keeps proxies from closing idle streams. */
    @Scheduled(fixedDelayString = "${insight.live.heartbeat-interval:PT20S}")
    public void heartbeat() {
        if (!emitters.isEmpty()) {
            broadcast(() -> SseEmitter.event().comment("keep-alive"));
        }
    }

    @Override
    public void destroy() {
        sender.shutdown();
        emitters.forEach(SseEmitter::complete);
        emitters.clear();
        try {
            sender.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Takes a builder factory because a built event is not meant to be sent twice. */
    private void broadcast(Supplier<SseEmitter.SseEventBuilder> event) {
        if (sender.isShutdown()) {
            return;
        }
        sender.execute(() -> {
            for (SseEmitter emitter : emitters) {
                try {
                    emitter.send(event.get());
                } catch (IOException | IllegalStateException e) {
                    drop(emitter, e);
                }
            }
        });
    }

    private void drop(SseEmitter emitter, Exception cause) {
        emitters.remove(emitter);
        log.debug("Dropped a live update stream: {}", cause.getMessage());
        try {
            emitter.completeWithError(cause);
        } catch (IllegalStateException alreadyCompleted) {
            // The stream had already ended
        }
    }

    private String toJson(LiveUpdate update) {
        try {
            return objectMapper.writeValueAsString(update);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialise live update", e);
        }
    }
}
