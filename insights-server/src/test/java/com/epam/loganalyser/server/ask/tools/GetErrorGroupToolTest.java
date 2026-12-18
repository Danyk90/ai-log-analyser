package com.epam.loganalyser.server.ask.tools;

import com.epam.loganalyser.server.domain.AiInsight;
import com.epam.loganalyser.server.domain.AiInsightRepository;
import com.epam.loganalyser.server.domain.ErrorEvent;
import com.epam.loganalyser.server.domain.ErrorEventRepository;
import com.epam.loganalyser.server.domain.ErrorGroup;
import com.epam.loganalyser.server.domain.ErrorGroupRepository;
import com.epam.loganalyser.server.domain.Severity;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GetErrorGroupToolTest {

    private static final String FINGERPRINT = "0123456789abcdef";
    private static final LocalDateTime SEEN = LocalDateTime.of(2026, 12, 11, 9, 0);
    private static final LocalDateTime LAST_SEEN = LocalDateTime.of(2026, 12, 12, 10, 30);

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private ErrorGroupRepository groupRepository;
    @Mock
    private ErrorEventRepository eventRepository;
    @Mock
    private AiInsightRepository insightRepository;

    private ErrorGroup group;
    private GetErrorGroupTool tool;

    @BeforeEach
    void setUp() {
        tool = new GetErrorGroupTool(groupRepository, eventRepository, insightRepository, objectMapper);
        group = new ErrorGroup(FINGERPRINT, "order-service", "java.lang.NullPointerException", SEEN);
        group.recordOccurrence(LAST_SEEN);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"fingerprint\":null}", "{\"fingerprint\":\"  \"}", "{\"fingerprint\":12}"})
    void requiresAFingerprint(String arguments) throws Exception {
        ToolResult result = tool.execute(objectMapper.readTree(arguments));

        assertThat(result.success()).isFalse();
        assertThat(result.content()).startsWith("ERROR:").contains("'fingerprint'");
        verifyNoInteractions(groupRepository, eventRepository, insightRepository);
    }

    @Test
    void rejectsUnknownFingerprint() {
        when(groupRepository.findById("ffffffffffffffff")).thenReturn(Optional.empty());

        ToolResult result = tool.execute(arguments("ffffffffffffffff"));

        assertThat(result.success()).isFalse();
        assertThat(result.content()).startsWith("ERROR:").contains("ffffffffffffffff");
        verifyNoInteractions(eventRepository, insightRepository);
    }

    @Test
    void returnsGroupWithLatestEventAndInsight() throws Exception {
        when(groupRepository.findById(FINGERPRINT)).thenReturn(Optional.of(group));
        when(eventRepository.findFirstByFingerprintOrderByOccurredAtDesc(FINGERPRINT))
                .thenReturn(Optional.of(event(stackTrace(3))));
        when(insightRepository.findByFingerprint(FINGERPRINT)).thenReturn(Optional.of(insight()));

        ToolResult result = tool.execute(arguments(FINGERPRINT));

        assertThat(result.success()).isTrue();
        assertThat(result.summary()).isEqualTo("java.lang.NullPointerException in order-service");
        JsonNode content = objectMapper.readTree(result.content());
        assertThat(content.path("fingerprint").asText()).isEqualTo(FINGERPRINT);
        assertThat(content.path("appName").asText()).isEqualTo("order-service");
        assertThat(content.path("exceptionClass").asText()).isEqualTo("java.lang.NullPointerException");
        assertThat(content.path("status").asText()).isEqualTo("NEW");
        assertThat(content.path("occurrences").asInt()).isEqualTo(2);
        assertThat(content.path("firstSeen").asText()).isEqualTo("2026-12-11T09:00");
        assertThat(content.path("lastSeen").asText()).isEqualTo("2026-12-12T10:30");

        JsonNode latest = content.path("latestEvent");
        assertThat(latest.path("occurredAt").asText()).isEqualTo("2026-12-12T10:30");
        assertThat(latest.path("component").asText()).isEqualTo("CartService");
        assertThat(latest.path("message").asText()).isEqualTo("Cart was null");
        assertThat(latest.path("stackTrace").asText()).contains("NullPointerException").contains("method2(");

        JsonNode insight = content.path("insight");
        assertThat(insight.path("summary").asText()).isEqualTo("Cart is null at checkout.");
        assertThat(insight.path("rootCause").asText()).isEqualTo("No null check.");
        assertThat(insight.path("suggestedFix").asText()).isEqualTo("Validate the cart.");
        assertThat(insight.path("severity").asText()).isEqualTo("HIGH");
        assertThat(insight.path("confidence").decimalValue()).isEqualByComparingTo(new BigDecimal("0.85"));
    }

    @Test
    void limitsTheStackTraceToTheFirstLines() throws Exception {
        when(groupRepository.findById(FINGERPRINT)).thenReturn(Optional.of(group));
        // Header plus 24 frames: 25 lines in total
        when(eventRepository.findFirstByFingerprintOrderByOccurredAtDesc(FINGERPRINT))
                .thenReturn(Optional.of(event(stackTrace(24))));

        ToolResult result = tool.execute(arguments(FINGERPRINT));

        String trace = objectMapper.readTree(result.content()).path("latestEvent").path("stackTrace").asText();
        assertThat(trace.lines().count()).isEqualTo(GetErrorGroupTool.STACK_TRACE_LINES);
        assertThat(trace).startsWith("java.lang.NullPointerException: Cart was null");
        // The header is line 1, so line 15 is the 14th frame, method13
        assertThat(trace).contains("method13(").doesNotContain("method14(");
    }

    @Test
    void keepsAShortStackTraceWhole() throws Exception {
        when(groupRepository.findById(FINGERPRINT)).thenReturn(Optional.of(group));
        String stackTrace = stackTrace(2);
        when(eventRepository.findFirstByFingerprintOrderByOccurredAtDesc(FINGERPRINT))
                .thenReturn(Optional.of(event(stackTrace)));

        ToolResult result = tool.execute(arguments(FINGERPRINT));

        String trace = objectMapper.readTree(result.content()).path("latestEvent").path("stackTrace").asText();
        assertThat(trace).isEqualTo(stackTrace);
    }

    @Test
    void omitsLatestEventAndInsightWhenThereAreNone() throws Exception {
        when(groupRepository.findById(FINGERPRINT)).thenReturn(Optional.of(group));
        when(eventRepository.findFirstByFingerprintOrderByOccurredAtDesc(FINGERPRINT)).thenReturn(Optional.empty());
        when(insightRepository.findByFingerprint(FINGERPRINT)).thenReturn(Optional.empty());

        ToolResult result = tool.execute(arguments(FINGERPRINT));

        assertThat(result.success()).isTrue();
        JsonNode content = objectMapper.readTree(result.content());
        assertThat(content.has("latestEvent")).isFalse();
        assertThat(content.has("insight")).isFalse();
        assertThat(content.path("fingerprint").asText()).isEqualTo(FINGERPRINT);
    }

    @Test
    void ignoresWhitespaceAroundTheFingerprint() {
        when(groupRepository.findById(FINGERPRINT)).thenReturn(Optional.of(group));

        ToolResult result = tool.execute(arguments("  " + FINGERPRINT + "  "));

        assertThat(result.success()).isTrue();
    }

    private JsonNode arguments(String fingerprint) {
        return objectMapper.createObjectNode().put("fingerprint", fingerprint);
    }

    private static ErrorEvent event(String stackTrace) {
        return new ErrorEvent("order-service", "CartService", LAST_SEEN, "ERROR", null, null, "Cart was null",
                "java.lang.NullPointerException", stackTrace, FINGERPRINT);
    }

    private static AiInsight insight() {
        return new AiInsight(FINGERPRINT, "Cart is null at checkout.", "No null check.", "Validate the cart.",
                Severity.HIGH, new BigDecimal("0.85"), "gpt-test", 1234, 0, SEEN);
    }

    private static String stackTrace(int frames) {
        return "java.lang.NullPointerException: Cart was null\n" + IntStream.range(0, frames)
                .mapToObj(i -> "\tat com.shop.CartService.method" + i + "(CartService.java:" + (10 + i) + ")")
                .collect(Collectors.joining("\n"));
    }
}
