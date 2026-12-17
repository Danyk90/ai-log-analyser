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
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FindSimilarErrorsToolTest {

    private static final String NPE = "java.lang.NullPointerException";
    private static final String FRAME = "com.shop.CartService.total";
    private static final String SOURCE = "aaaaaaaaaaaaaaaa";
    private static final LocalDateTime SEEN = LocalDateTime.of(2026, 12, 11, 9, 0);

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private ErrorGroupRepository groupRepository;
    @Mock
    private ErrorEventRepository eventRepository;
    @Mock
    private AiInsightRepository insightRepository;

    private FindSimilarErrorsTool tool;

    @BeforeEach
    void setUp() {
        tool = new FindSimilarErrorsTool(groupRepository, eventRepository, insightRepository, objectMapper);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"limit\":3}", "{\"fingerprint\":\" \",\"frame\":null}"})
    void needsAFingerprintOrAnExceptionClassOrAFrame(String arguments) throws Exception {
        ToolResult result = tool.execute(objectMapper.readTree(arguments));

        assertThat(result.success()).isFalse();
        assertThat(result.content()).startsWith("ERROR:").contains("fingerprint");
        verifyNoInteractions(groupRepository, eventRepository, insightRepository);
    }

    @Test
    void rejectsUnknownFingerprint() {
        when(groupRepository.findById("ffffffffffffffff")).thenReturn(Optional.empty());

        ToolResult result = tool.execute(args().put("fingerprint", "ffffffffffffffff"));

        assertThat(result.success()).isFalse();
        assertThat(result.content()).contains("ffffffffffffffff");
        verify(groupRepository, never()).findTop50ByExceptionClassOrderByLastSeenDesc(anyString());
        verifyNoInteractions(eventRepository, insightRepository);
    }

    @Test
    void excludesTheSourceGroupFromItsOwnResult() throws Exception {
        ErrorGroup source = group(SOURCE, NPE, SEEN);
        ErrorGroup other = group("bbbbbbbbbbbbbbbb", NPE, SEEN.minusDays(1));
        when(groupRepository.findById(SOURCE)).thenReturn(Optional.of(source));
        when(eventRepository.findFirstByFingerprintOrderByOccurredAtDesc(SOURCE))
                .thenReturn(Optional.of(event(SOURCE, NPE, stackTraceWithFrame("com.shop.CartService", "total"))));
        when(groupRepository.findTop50ByExceptionClassOrderByLastSeenDesc(NPE)).thenReturn(List.of(source, other));
        when(eventRepository.findFingerprintsWithFrame(eq(FRAME), any(Pageable.class)))
                .thenReturn(List.of(SOURCE, other.getFingerprint()));

        ToolResult result = tool.execute(args().put("fingerprint", SOURCE));

        assertThat(result.success()).isTrue();
        JsonNode content = objectMapper.readTree(result.content());
        assertThat(fingerprints(content)).containsExactly("bbbbbbbbbbbbbbbb");
        assertThat(content.path("matchedOn").path("exceptionClass").asText()).isEqualTo(NPE);
        assertThat(content.path("matchedOn").path("frame").asText()).isEqualTo(FRAME);
        assertThat(result.summary()).isEqualTo("1 similar group");
    }

    @Test
    void usesTheFirstApplicationFrameOfTheLatestEvent() {
        ErrorGroup source = group(SOURCE, NPE, SEEN);
        String stackTrace = NPE + "\n\tat java.base/java.util.Objects.requireNonNull(Objects.java:233)\n"
                + "\tat org.springframework.web.servlet.FrameworkServlet.service(FrameworkServlet.java:1)\n"
                + "\tat com.shop.CartService.total(CartService.java:42)\n"
                + "\tat com.shop.CheckoutController.pay(CheckoutController.java:17)";
        when(groupRepository.findById(SOURCE)).thenReturn(Optional.of(source));
        when(eventRepository.findFirstByFingerprintOrderByOccurredAtDesc(SOURCE))
                .thenReturn(Optional.of(event(SOURCE, NPE, stackTrace)));

        tool.execute(args().put("fingerprint", SOURCE));

        verify(eventRepository).findFingerprintsWithFrame(eq(FRAME), any(Pageable.class));
    }

    @Test
    void matchesOnlyTheExceptionClassWhenTheSourceHasNoEvent() throws Exception {
        ErrorGroup source = group(SOURCE, NPE, SEEN);
        ErrorGroup other = group("bbbbbbbbbbbbbbbb", NPE, SEEN.minusDays(1));
        when(groupRepository.findById(SOURCE)).thenReturn(Optional.of(source));
        when(eventRepository.findFirstByFingerprintOrderByOccurredAtDesc(SOURCE)).thenReturn(Optional.empty());
        when(groupRepository.findTop50ByExceptionClassOrderByLastSeenDesc(NPE)).thenReturn(List.of(source, other));

        ToolResult result = tool.execute(args().put("fingerprint", SOURCE));

        JsonNode content = objectMapper.readTree(result.content());
        assertThat(fingerprints(content)).containsExactly("bbbbbbbbbbbbbbbb");
        assertThat(content.path("matchedOn").path("frame").isNull()).isTrue();
        verify(eventRepository, never()).findFingerprintsWithFrame(anyString(), any(Pageable.class));
    }

    @Test
    void ranksAGroupSharingClassAndFrameAboveOneSharingOnlyTheClass() throws Exception {
        ErrorGroup classOnly = group("cccccccccccccccc", NPE, SEEN.plusDays(5));
        ErrorGroup both = group("bbbbbbbbbbbbbbbb", NPE, SEEN);
        when(groupRepository.findTop50ByExceptionClassOrderByLastSeenDesc(NPE)).thenReturn(List.of(classOnly, both));
        when(eventRepository.findFingerprintsWithFrame(eq(FRAME), any(Pageable.class)))
                .thenReturn(List.of(both.getFingerprint()));

        ToolResult result = tool.execute(args().put("exception_class", NPE).put("frame", FRAME));

        JsonNode similar = objectMapper.readTree(result.content()).path("similar");
        assertThat(similar).hasSize(2);
        assertThat(similar.get(0).path("fingerprint").asText()).isEqualTo("bbbbbbbbbbbbbbbb");
        assertThat(reasons(similar.get(0))).containsExactly("same exception class", "same application frame");
        assertThat(similar.get(1).path("fingerprint").asText()).isEqualTo("cccccccccccccccc");
        assertThat(reasons(similar.get(1))).containsExactly("same exception class");
    }

    @Test
    void ranksAFrameOnlyMatchAboveAClassOnlyMatch() throws Exception {
        ErrorGroup classOnly = group("cccccccccccccccc", NPE, SEEN.plusDays(5));
        ErrorGroup frameOnly = group("dddddddddddddddd", "java.lang.IllegalStateException", SEEN);
        when(groupRepository.findTop50ByExceptionClassOrderByLastSeenDesc(NPE)).thenReturn(List.of(classOnly));
        when(eventRepository.findFingerprintsWithFrame(eq(FRAME), any(Pageable.class)))
                .thenReturn(List.of("dddddddddddddddd"));
        when(groupRepository.findById("dddddddddddddddd")).thenReturn(Optional.of(frameOnly));

        ToolResult result = tool.execute(args().put("exception_class", NPE).put("frame", FRAME));

        JsonNode similar = objectMapper.readTree(result.content()).path("similar");
        assertThat(fingerprints(objectMapper.readTree(result.content())))
                .containsExactly("dddddddddddddddd", "cccccccccccccccc");
        assertThat(reasons(similar.get(0))).containsExactly("same application frame");
    }

    @Test
    void ranksEqualScoresByMostRecentlySeen() throws Exception {
        ErrorGroup older = group("1111111111111111", NPE, SEEN);
        ErrorGroup newest = group("3333333333333333", NPE, SEEN.plusDays(2));
        ErrorGroup newer = group("2222222222222222", NPE, SEEN.plusDays(1));
        when(groupRepository.findTop50ByExceptionClassOrderByLastSeenDesc(NPE))
                .thenReturn(List.of(older, newest, newer));

        ToolResult result = tool.execute(args().put("exception_class", NPE));

        assertThat(fingerprints(objectMapper.readTree(result.content())))
                .containsExactly("3333333333333333", "2222222222222222", "1111111111111111");
    }

    @Test
    void skipsFrameMatchesWhoseGroupIsGone() throws Exception {
        when(eventRepository.findFingerprintsWithFrame(eq(FRAME), any(Pageable.class)))
                .thenReturn(List.of("eeeeeeeeeeeeeeee"));
        when(groupRepository.findById("eeeeeeeeeeeeeeee")).thenReturn(Optional.empty());

        ToolResult result = tool.execute(args().put("frame", FRAME));

        assertThat(result.success()).isTrue();
        assertThat(objectMapper.readTree(result.content()).path("similar")).isEmpty();
        assertThat(result.summary()).isEqualTo("0 similar groups");
    }

    @Test
    void defaultsTheLimit() throws Exception {
        when(groupRepository.findTop50ByExceptionClassOrderByLastSeenDesc(NPE)).thenReturn(groups(12));

        ToolResult result = tool.execute(args().put("exception_class", NPE));

        assertThat(objectMapper.readTree(result.content()).path("similar")).hasSize(FindSimilarErrorsTool.DEFAULT_LIMIT);
        assertThat(result.summary()).isEqualTo(FindSimilarErrorsTool.DEFAULT_LIMIT + " similar groups");
    }

    @ParameterizedTest
    @CsvSource({"0, 1", "-5, 1", "1, 1", "3, 3", "10, 10", "11, 10", "999, 10", "'\"abc\"', 5", "null, 5"})
    void clampsTheLimitBetweenOneAndTheMaximum(String limit, int expected) throws Exception {
        when(groupRepository.findTop50ByExceptionClassOrderByLastSeenDesc(NPE)).thenReturn(groups(12));
        JsonNode arguments = objectMapper.readTree("{\"exception_class\":\"" + NPE + "\",\"limit\":" + limit + "}");

        ToolResult result = tool.execute(arguments);

        assertThat(objectMapper.readTree(result.content()).path("similar")).hasSize(expected);
    }

    @Test
    void includesSummaryAndSuggestedFixWhenThereIsAnInsight() throws Exception {
        ErrorGroup withInsight = group("bbbbbbbbbbbbbbbb", NPE, SEEN);
        ErrorGroup withoutInsight = group("cccccccccccccccc", NPE, SEEN.minusDays(1));
        when(groupRepository.findTop50ByExceptionClassOrderByLastSeenDesc(NPE))
                .thenReturn(List.of(withInsight, withoutInsight));
        when(insightRepository.findByFingerprint("bbbbbbbbbbbbbbbb")).thenReturn(Optional.of(new AiInsight(
                "bbbbbbbbbbbbbbbb", "Cart is null at checkout.", "No null check.", "Validate the cart.",
                Severity.HIGH, new BigDecimal("0.85"), "gpt-test", 1234, 0, SEEN)));
        when(insightRepository.findByFingerprint("cccccccccccccccc")).thenReturn(Optional.empty());

        ToolResult result = tool.execute(args().put("exception_class", NPE));

        JsonNode similar = objectMapper.readTree(result.content()).path("similar");
        assertThat(similar.get(0).path("summary").asText()).isEqualTo("Cart is null at checkout.");
        assertThat(similar.get(0).path("suggestedFix").asText()).isEqualTo("Validate the cart.");
        assertThat(similar.get(1).has("summary")).isFalse();
        assertThat(similar.get(1).has("suggestedFix")).isFalse();
    }

    @Test
    void describesEachSimilarGroup() throws Exception {
        ErrorGroup group = group("bbbbbbbbbbbbbbbb", NPE, SEEN);
        group.recordOccurrence(SEEN.plusHours(1));
        when(groupRepository.findTop50ByExceptionClassOrderByLastSeenDesc(NPE)).thenReturn(List.of(group));

        ToolResult result = tool.execute(args().put("exception_class", NPE));

        JsonNode first = objectMapper.readTree(result.content()).path("similar").get(0);
        assertThat(first.path("appName").asText()).isEqualTo("order-service");
        assertThat(first.path("exceptionClass").asText()).isEqualTo(NPE);
        assertThat(first.path("occurrences").asInt()).isEqualTo(2);
        assertThat(first.path("lastSeen").asText()).isEqualTo("2026-12-11T10:00");
        assertThat(first.path("status").asText()).isEqualTo("NEW");
    }

    @Test
    void rejectsAFrameLongerThanTheLimit() {
        ToolResult result = tool.execute(args().put("frame", "a".repeat(301)));

        assertThat(result.success()).isFalse();
        assertThat(result.content()).startsWith("ERROR:").contains("300");
        verifyNoInteractions(groupRepository, eventRepository, insightRepository);
    }

    @Test
    void acceptsAFrameOfExactlyTheMaximumLength() {
        String frame = "a".repeat(300);

        ToolResult result = tool.execute(args().put("frame", frame));

        assertThat(result.success()).isTrue();
        verify(eventRepository).findFingerprintsWithFrame(eq(frame), any(Pageable.class));
    }

    @Test
    void passesTheEscapedFrameAndAPageOfFiftyToTheEventQuery() {
        tool.execute(args().put("frame", "com.shop.Cart_Service.total"));

        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(eventRepository).findFingerprintsWithFrame(eq("com.shop.Cart\\_Service.total"), page.capture());
        assertThat(page.getValue().getPageNumber()).isZero();
        assertThat(page.getValue().getPageSize()).isEqualTo(50);
    }

    @Test
    void escapesLikeWildcardsAndTheEscapeCharacter() {
        assertThat(FindSimilarErrorsTool.escapeLike("plain.Frame.method")).isEqualTo("plain.Frame.method");
        assertThat(FindSimilarErrorsTool.escapeLike("100%")).isEqualTo("100\\%");
        assertThat(FindSimilarErrorsTool.escapeLike("snake_case")).isEqualTo("snake\\_case");
        assertThat(FindSimilarErrorsTool.escapeLike("a\\b")).isEqualTo("a\\\\b");
        assertThat(FindSimilarErrorsTool.escapeLike("\\%_")).isEqualTo("\\\\\\%\\_");
    }

    private ObjectNode args() {
        return objectMapper.createObjectNode();
    }

    private static List<ErrorGroup> groups(int count) {
        List<ErrorGroup> groups = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            groups.add(group(String.format("%016d", i), NPE, SEEN.plusMinutes(i)));
        }
        return groups;
    }

    private static ErrorGroup group(String fingerprint, String exceptionClass, LocalDateTime lastSeen) {
        return new ErrorGroup(fingerprint, "order-service", exceptionClass, lastSeen);
    }

    private static ErrorEvent event(String fingerprint, String exceptionClass, String stackTrace) {
        return new ErrorEvent("order-service", "CartService", SEEN, "ERROR", null, null, "Cart was null",
                exceptionClass, stackTrace, fingerprint);
    }

    private static String stackTraceWithFrame(String className, String method) {
        return NPE + "\n\tat java.base/java.util.Objects.requireNonNull(Objects.java:233)\n\tat " + className + "."
                + method + "(CartService.java:42)";
    }

    private static List<String> fingerprints(JsonNode content) {
        List<String> fingerprints = new ArrayList<>();
        content.path("similar").forEach(group -> fingerprints.add(group.path("fingerprint").asText()));
        return fingerprints;
    }

    private static List<String> reasons(JsonNode group) {
        List<String> reasons = new ArrayList<>();
        group.path("matchReasons").forEach(reason -> reasons.add(reason.asText()));
        return reasons;
    }
}
