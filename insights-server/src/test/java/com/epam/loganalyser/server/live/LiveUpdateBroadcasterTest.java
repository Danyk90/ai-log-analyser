package com.epam.loganalyser.server.live;

import com.epam.loganalyser.server.domain.ErrorGroupChangedEvent;
import com.epam.loganalyser.server.domain.ErrorGroupChangedEvent.Change;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter.DataWithMediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

class LiveUpdateBroadcasterTest {

    private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private InlineExecutor sender;
    private List<FakeEmitter> created;
    private IOException failNewEmittersWith;
    private LiveUpdateBroadcaster broadcaster;

    @BeforeEach
    void setUp() {
        sender = new InlineExecutor();
        created = new ArrayList<>();
        failNewEmittersWith = null;
        broadcaster = broadcasterWithMaxSubscribers(2);
    }

    private LiveUpdateBroadcaster broadcasterWithMaxSubscribers(int max) {
        LiveUpdateProperties properties = new LiveUpdateProperties(max, null, null, Duration.ofSeconds(3));
        return new LiveUpdateBroadcaster(properties, objectMapper, clock, () -> {
            FakeEmitter emitter = new FakeEmitter();
            emitter.failure = failNewEmittersWith;
            created.add(emitter);
            return emitter;
        }, sender);
    }

    @Test
    void subscribeSendsAConnectedEventWithTheReconnectDelay() {
        Optional<SseEmitter> emitter = broadcaster.subscribe();

        assertThat(emitter).containsSame(created.get(0));
        assertThat(broadcaster.subscriberCount()).isEqualTo(1);
        FakeEmitter fake = created.get(0);
        assertThat(fake.sent).hasSize(1);
        assertThat(fake.sent.get(0)).contains("event:connected").contains("retry:3000").contains("data:{}");
    }

    @Test
    void subscribeReturnsEmptyOnceTheLimitIsReached() {
        assertThat(broadcaster.subscribe()).isPresent();
        assertThat(broadcaster.subscribe()).isPresent();

        assertThat(broadcaster.subscribe()).isEmpty();

        assertThat(broadcaster.subscriberCount()).isEqualTo(2);
        assertThat(created).hasSize(2);
    }

    @Test
    void aCompletedStreamFreesItsSlot() {
        broadcaster.subscribe();
        broadcaster.subscribe();

        created.get(0).completionCallback.run();

        assertThat(broadcaster.subscriberCount()).isEqualTo(1);
        assertThat(broadcaster.subscribe()).isPresent();
        assertThat(broadcaster.subscriberCount()).isEqualTo(2);
    }

    @Test
    void anErroredStreamFreesItsSlot() {
        broadcaster.subscribe();
        broadcaster.subscribe();

        created.get(1).errorCallback.accept(new IOException("broken pipe"));

        assertThat(broadcaster.subscriberCount()).isEqualTo(1);
        assertThat(broadcaster.subscribe()).isPresent();
    }

    @Test
    void aTimedOutStreamIsCompletedAndFreesItsSlot() {
        broadcaster.subscribe();
        broadcaster.subscribe();

        created.get(0).timeoutCallback.run();

        assertThat(created.get(0).completed).isTrue();
        assertThat(broadcaster.subscriberCount()).isEqualTo(1);
        assertThat(broadcaster.subscribe()).isPresent();
    }

    @Test
    void errorGroupChangesReachEverySubscriberAsJson() throws Exception {
        broadcaster.subscribe();
        broadcaster.subscribe();

        broadcaster.onErrorGroupChanged(new ErrorGroupChangedEvent("fp-1", Change.ANALYZED));

        for (FakeEmitter emitter : created) {
            assertThat(emitter.sent).hasSize(2);
            String event = emitter.sent.get(1);
            assertThat(event).contains("event:error-group").contains("id:1");
            JsonNode json = objectMapper.readTree(dataOf(event));
            assertThat(json.get("fingerprint").asText()).isEqualTo("fp-1");
            assertThat(json.get("change").asText()).isEqualTo("ANALYZED");
            assertThat(json.get("at").asText()).isEqualTo("2026-12-17T10:00:00Z");
        }
    }

    @Test
    void eventIdsIncrease() {
        broadcaster.subscribe();

        broadcaster.onErrorGroupChanged(new ErrorGroupChangedEvent("fp-1", Change.NEW_GROUP));
        broadcaster.onErrorGroupChanged(new ErrorGroupChangedEvent("fp-1", Change.OCCURRENCE));
        broadcaster.onErrorGroupChanged(new ErrorGroupChangedEvent("fp-2", Change.NEW_GROUP));

        List<String> sent = created.get(0).sent;
        assertThat(sent).hasSize(4);
        assertThat(sent.get(1)).contains("id:1\n");
        assertThat(sent.get(2)).contains("id:2\n");
        assertThat(sent.get(3)).contains("id:3\n");
    }

    @Test
    void aSubscriberThatFailsToReceiveIsDroppedWithoutAffectingTheOthers() {
        broadcaster = broadcasterWithMaxSubscribers(3);
        broadcaster.subscribe();
        broadcaster.subscribe();
        broadcaster.subscribe();
        FakeEmitter healthy = created.get(0);
        FakeEmitter dead = created.get(1);
        FakeEmitter other = created.get(2);
        dead.failure = new IOException("connection reset");

        broadcaster.onErrorGroupChanged(new ErrorGroupChangedEvent("fp-1", Change.NEW_GROUP));

        assertThat(broadcaster.subscriberCount()).isEqualTo(2);
        assertThat(healthy.sent).hasSize(2);
        assertThat(other.sent).hasSize(2);
        assertThat(dead.completedWithError).hasMessage("connection reset");
    }

    @Test
    void aDroppedSubscriberIsNotTriedAgain() {
        broadcaster.subscribe();
        broadcaster.subscribe();
        FakeEmitter dead = created.get(1);
        dead.failure = new IOException("connection reset");

        broadcaster.onErrorGroupChanged(new ErrorGroupChangedEvent("fp-1", Change.NEW_GROUP));
        int attemptsAfterFirstEvent = dead.sendAttempts;
        broadcaster.onErrorGroupChanged(new ErrorGroupChangedEvent("fp-1", Change.OCCURRENCE));
        broadcaster.heartbeat();

        assertThat(dead.sendAttempts).isEqualTo(attemptsAfterFirstEvent);
        assertThat(created.get(0).sent).hasSize(4);
    }

    @Test
    void aStreamThatIsAlreadyClosedIsDroppedToo() {
        broadcaster.subscribe();
        created.get(0).failureUnchecked = new IllegalStateException("ResponseBodyEmitter has already completed");

        broadcaster.onErrorGroupChanged(new ErrorGroupChangedEvent("fp-1", Change.NEW_GROUP));

        assertThat(broadcaster.subscriberCount()).isZero();
    }

    @Test
    void heartbeatSendsACommentToSubscribers() {
        broadcaster.subscribe();
        broadcaster.subscribe();

        broadcaster.heartbeat();

        for (FakeEmitter emitter : created) {
            assertThat(emitter.sent).hasSize(2);
            assertThat(emitter.sent.get(1)).isEqualTo(":keep-alive\n\n");
        }
    }

    @Test
    void heartbeatDoesNothingWithoutSubscribers() {
        broadcaster.heartbeat();

        assertThat(created).isEmpty();
        assertThat(sender.executed).isZero();
    }

    @Test
    void aFailingInitialSendReturnsEmptyAndLeavesNothingRegistered() {
        failNewEmittersWith = new IOException("client went away");

        Optional<SseEmitter> emitter = broadcaster.subscribe();

        assertThat(emitter).isEmpty();
        assertThat(broadcaster.subscriberCount()).isZero();
        assertThat(created.get(0).completedWithError).hasMessage("client went away");
    }

    @Test
    void aFailedSubscriptionDoesNotUseUpASlot() {
        failNewEmittersWith = new IOException("client went away");
        broadcaster.subscribe();
        broadcaster.subscribe();
        failNewEmittersWith = null;

        assertThat(broadcaster.subscribe()).isPresent();
        assertThat(broadcaster.subscribe()).isPresent();
        assertThat(broadcaster.subscriberCount()).isEqualTo(2);
    }

    @Test
    void destroyCompletesEveryEmitterAndEmptiesTheList() {
        broadcaster.subscribe();
        broadcaster.subscribe();

        broadcaster.destroy();

        assertThat(created).allSatisfy(emitter -> assertThat(emitter.completed).isTrue());
        assertThat(broadcaster.subscriberCount()).isZero();
        assertThat(sender.isShutdown()).isTrue();
    }

    @Test
    void eventsAfterDestroyAreIgnored() {
        broadcaster.subscribe();
        broadcaster.destroy();
        int tasksBefore = sender.executed;
        int sentBefore = created.get(0).sent.size();

        broadcaster.onErrorGroupChanged(new ErrorGroupChangedEvent("fp-1", Change.NEW_GROUP));
        broadcaster.heartbeat();

        assertThat(sender.executed).isEqualTo(tasksBefore);
        assertThat(created.get(0).sent).hasSize(sentBefore);
    }

    private static String dataOf(String event) {
        return event.lines()
                .filter(line -> line.startsWith("data:"))
                .map(line -> line.substring("data:".length()))
                .findFirst()
                .orElseThrow();
    }

    /** Runs tasks on the calling thread so the tests need no waiting. */
    private static class InlineExecutor extends AbstractExecutorService {

        private boolean shutdown;
        int executed;

        @Override
        public void execute(Runnable command) {
            executed++;
            command.run();
        }

        @Override
        public void shutdown() {
            shutdown = true;
        }

        @Override
        public List<Runnable> shutdownNow() {
            shutdown = true;
            return List.of();
        }

        @Override
        public boolean isShutdown() {
            return shutdown;
        }

        @Override
        public boolean isTerminated() {
            return shutdown;
        }

        @Override
        public boolean awaitTermination(long timeout, TimeUnit unit) {
            return shutdown;
        }
    }

    /** Records what would be written to the browser; can be told to behave like a dead connection. */
    private static class FakeEmitter extends SseEmitter {

        final List<String> sent = new ArrayList<>();
        int sendAttempts;
        IOException failure;
        RuntimeException failureUnchecked;
        boolean completed;
        Throwable completedWithError;
        Runnable completionCallback;
        Runnable timeoutCallback;
        Consumer<Throwable> errorCallback;

        @Override
        public void send(SseEventBuilder builder) throws IOException {
            sendAttempts++;
            if (failure != null) {
                throw failure;
            }
            if (failureUnchecked != null) {
                throw failureUnchecked;
            }
            StringBuilder text = new StringBuilder();
            for (DataWithMediaType part : builder.build()) {
                text.append(part.getData());
            }
            sent.add(text.toString());
        }

        @Override
        public void send(Object object, MediaType mediaType) throws IOException {
            throw new AssertionError("The broadcaster is expected to send through SseEventBuilder");
        }

        @Override
        public void complete() {
            completed = true;
        }

        @Override
        public void completeWithError(Throwable ex) {
            completedWithError = ex;
        }

        @Override
        public void onCompletion(Runnable callback) {
            completionCallback = callback;
        }

        @Override
        public void onTimeout(Runnable callback) {
            timeoutCallback = callback;
        }

        @Override
        public void onError(Consumer<Throwable> callback) {
            errorCallback = callback;
        }
    }
}
