package com.epam.loganalyser.server.ask.tools;

import com.epam.loganalyser.server.ai.ToolDefinition;
import com.epam.loganalyser.server.domain.AiInsightRepository;
import com.epam.loganalyser.server.domain.ErrorEventRepository;
import com.epam.loganalyser.server.domain.ErrorGroup;
import com.epam.loganalyser.server.domain.ErrorGroupRepository;
import com.epam.loganalyser.server.fingerprint.StackFrames;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * {@code find_similar_errors}: other error groups that look like the same problem, with their fixes.
 *
 * <p>This is the SQL version, until lite RAG (Week 3 item 6) replaces the matching with embeddings behind the same
 * tool contract. A group matches when it has the same exception class or the same first application frame; a
 * shared frame weighs more, because it points at the same code. All queries are parameterised: the model's input
 * never becomes SQL text.
 */
@Component
public class FindSimilarErrorsTool implements AgentTool {

    public static final String NAME = "find_similar_errors";

    static final int DEFAULT_LIMIT = 5;
    static final int MAX_LIMIT = 10;

    private static final int CLASS_SCORE = 1;
    private static final int FRAME_SCORE = 2;
    private static final int MAX_FRAME_LENGTH = 300;

    private static final ToolDefinition DEFINITION = new ToolDefinition(NAME,
            "Finds error groups similar to a given one, by exception class and first application stack frame, "
                    + "with their AI summary and suggested fix. Give a fingerprint, or an exception class and/or a "
                    + "frame such as com.shop.CheckoutService.checkout.",
            ToolParameters.builder()
                    .string("fingerprint", "Fingerprint of the error group to compare with.", false)
                    .string("exception_class", "Fully qualified exception class, used if no fingerprint is given.", false)
                    .string("frame", "Stack frame as package.Class.method, used if no fingerprint is given.", false)
                    .integer("limit", "How many similar groups to return, 1 to " + MAX_LIMIT + "; default "
                            + DEFAULT_LIMIT + ".", false)
                    .build());

    private final ErrorGroupRepository groupRepository;
    private final ErrorEventRepository eventRepository;
    private final AiInsightRepository insightRepository;
    private final ToolJson json;

    public FindSimilarErrorsTool(ErrorGroupRepository groupRepository, ErrorEventRepository eventRepository,
                                 AiInsightRepository insightRepository, ObjectMapper objectMapper) {
        this.groupRepository = groupRepository;
        this.eventRepository = eventRepository;
        this.insightRepository = insightRepository;
        this.json = new ToolJson(objectMapper);
    }

    @Override
    public ToolDefinition definition() {
        return DEFINITION;
    }

    @Override
    @Transactional(readOnly = true)
    public ToolResult execute(JsonNode arguments) {
        String fingerprint = ToolJson.text(arguments, "fingerprint");
        String exceptionClass = ToolJson.text(arguments, "exception_class");
        String frame = ToolJson.text(arguments, "frame");
        int limit = limit(arguments);

        if (fingerprint != null) {
            Optional<ErrorGroup> source = groupRepository.findById(fingerprint);
            if (source.isEmpty()) {
                return ToolResult.failure("No error group has the fingerprint " + fingerprint + ".");
            }
            exceptionClass = source.get().getExceptionClass();
            frame = eventRepository.findFirstByFingerprintOrderByOccurredAtDesc(fingerprint)
                    .flatMap(event -> StackFrames.firstApplicationFrame(event.getStackTrace()))
                    .orElse(null);
        }
        if (exceptionClass == null && frame == null) {
            return ToolResult.failure("Give a fingerprint, or an exception_class and/or a frame.");
        }
        if (frame != null && frame.length() > MAX_FRAME_LENGTH) {
            return ToolResult.failure("The frame is longer than " + MAX_FRAME_LENGTH + " characters.");
        }

        Map<String, Candidate> candidates = new LinkedHashMap<>();
        if (exceptionClass != null) {
            for (ErrorGroup group : groupRepository.findTop50ByExceptionClassOrderByLastSeenDesc(exceptionClass)) {
                candidates.computeIfAbsent(group.getFingerprint(), key -> new Candidate(group)).add(CLASS_SCORE,
                        "same exception class");
            }
        }
        if (frame != null) {
            Set<String> withFrame = new HashSet<>(
                    eventRepository.findFingerprintsWithFrame(escapeLike(frame), PageRequest.of(0, 50)));
            for (String match : withFrame) {
                Candidate candidate = candidates.get(match);
                if (candidate == null) {
                    Optional<ErrorGroup> group = groupRepository.findById(match);
                    if (group.isEmpty()) {
                        continue;
                    }
                    candidate = new Candidate(group.get());
                    candidates.put(match, candidate);
                }
                candidate.add(FRAME_SCORE, "same application frame");
            }
        }
        if (fingerprint != null) {
            candidates.remove(fingerprint);
        }

        List<Candidate> ranked = candidates.values().stream()
                .sorted(Comparator.comparingInt(Candidate::score).reversed()
                        .thenComparing(candidate -> candidate.group.getLastSeen(), Comparator.reverseOrder()))
                .limit(limit)
                .toList();

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("matchedOn", matchedOn(exceptionClass, frame));
        output.put("similar", ranked.stream().map(this::describe).toList());
        String summary = ranked.size() + (ranked.size() == 1 ? " similar group" : " similar groups");
        return ToolResult.success(json.write(output), summary);
    }

    private Map<String, Object> describe(Candidate candidate) {
        ErrorGroup group = candidate.group;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("fingerprint", group.getFingerprint());
        result.put("appName", group.getAppName());
        result.put("exceptionClass", group.getExceptionClass());
        result.put("occurrences", group.getOccurrences());
        result.put("lastSeen", ToolJson.value(group.getLastSeen()));
        result.put("status", ToolJson.value(group.getStatus()));
        result.put("matchReasons", candidate.reasons);
        insightRepository.findByFingerprint(group.getFingerprint()).ifPresent(insight -> {
            result.put("summary", insight.getSummary());
            result.put("suggestedFix", ToolJson.value(insight.getSuggestedFix()));
        });
        return result;
    }

    private static Map<String, Object> matchedOn(String exceptionClass, String frame) {
        Map<String, Object> matchedOn = new LinkedHashMap<>();
        matchedOn.put("exceptionClass", exceptionClass);
        matchedOn.put("frame", frame);
        return matchedOn;
    }

    private static int limit(JsonNode arguments) {
        JsonNode limit = arguments.get("limit");
        if (limit == null || !limit.canConvertToInt()) {
            return DEFAULT_LIMIT;
        }
        return Math.max(1, Math.min(MAX_LIMIT, limit.asInt()));
    }

    /** Escapes LIKE wildcards so the frame is matched as plain text. */
    static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static final class Candidate {

        private final ErrorGroup group;
        private final List<String> reasons = new ArrayList<>();
        private int score;

        private Candidate(ErrorGroup group) {
            this.group = group;
        }

        private void add(int points, String reason) {
            score += points;
            reasons.add(reason);
        }

        private int score() {
            return score;
        }
    }
}
