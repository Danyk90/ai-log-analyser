package com.epam.loganalyser.server.live;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * The live update stream the dashboard pages listen to.
 */
@RestController
public class LiveUpdateController {

    private final LiveUpdateBroadcaster broadcaster;

    public LiveUpdateController(LiveUpdateBroadcaster broadcaster) {
        this.broadcaster = broadcaster;
    }

    @GetMapping(path = "/live/errors", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> stream() {
        return broadcaster.subscribe()
                .map(emitter -> ResponseEntity.ok()
                        // Stops reverse proxies such as nginx from buffering the stream
                        .header("X-Accel-Buffering", "no")
                        .header(HttpHeaders.CACHE_CONTROL, "no-cache")
                        .body(emitter))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .header(HttpHeaders.RETRY_AFTER, "10")
                        .build());
    }
}
