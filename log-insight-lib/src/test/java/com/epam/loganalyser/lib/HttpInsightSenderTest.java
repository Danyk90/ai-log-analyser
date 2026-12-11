package com.epam.loganalyser.lib;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HttpInsightSenderTest {

    private HttpServer server;
    private final AtomicReference<String> receivedBody = new AtomicReference<>();
    private final AtomicInteger responseStatus = new AtomicInteger(202);

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext(HttpInsightSender.EVENTS_PATH, exchange -> {
            receivedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(responseStatus.get(), -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void postsPayloadAsJson() throws Exception {
        sender().send(payload());

        assertThat(receivedBody.get())
                .contains("\"appName\":\"order-service\"")
                .contains("\"exceptionClass\":\"java.lang.NullPointerException\"")
                .contains("\"occurredAt\":\"2026-12-11T10:15:30Z\"");
    }

    @Test
    void failsOnNonSuccessStatus() {
        responseStatus.set(500);

        assertThatThrownBy(() -> sender().send(payload()))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("500");
    }

    @Test
    void ignoresTrailingSlashInServerUrl() {
        HttpInsightSender sender = new HttpInsightSender("http://localhost:8080/", Duration.ofSeconds(1));

        assertThat(sender.eventsUri()).hasToString("http://localhost:8080/api/events");
    }

    private HttpInsightSender sender() {
        return new HttpInsightSender("http://localhost:" + server.getAddress().getPort(), Duration.ofSeconds(2));
    }

    private static ErrorEventPayload payload() {
        return new ErrorEventPayload("order-service", "CheckoutService", Instant.parse("2026-12-11T10:15:30Z"),
                "ERROR", "Checkout failed", "java.lang.NullPointerException",
                "java.lang.NullPointerException: cart is null", null, null);
    }
}
