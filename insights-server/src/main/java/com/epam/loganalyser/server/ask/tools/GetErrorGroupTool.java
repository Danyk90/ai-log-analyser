package com.epam.loganalyser.server.ask.tools;

import com.epam.loganalyser.server.ai.ToolDefinition;
import com.epam.loganalyser.server.domain.AiInsight;
import com.epam.loganalyser.server.domain.AiInsightRepository;
import com.epam.loganalyser.server.domain.ErrorEvent;
import com.epam.loganalyser.server.domain.ErrorEventRepository;
import com.epam.loganalyser.server.domain.ErrorGroup;
import com.epam.loganalyser.server.domain.ErrorGroupRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * {@code get_error_group}: one error group with its latest event and its AI insight.
 */
@Component
public class GetErrorGroupTool implements AgentTool {

    public static final String NAME = "get_error_group";

    /** Enough of the trace to see where it failed. */
    static final int STACK_TRACE_LINES = 15;

    private static final ToolDefinition DEFINITION = new ToolDefinition(NAME,
            "Returns one error group by fingerprint: counts and dates, the latest occurrence with its stack trace, "
                    + "and the AI insight (summary, root cause, suggested fix, severity) if it was analysed.",
            ToolParameters.builder()
                    .string("fingerprint", "The 16-character fingerprint of the error group.", true)
                    .build());

    private final ErrorGroupRepository groupRepository;
    private final ErrorEventRepository eventRepository;
    private final AiInsightRepository insightRepository;
    private final ToolJson json;

    public GetErrorGroupTool(ErrorGroupRepository groupRepository, ErrorEventRepository eventRepository,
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
        if (fingerprint == null) {
            return ToolResult.failure("The argument 'fingerprint' is required.");
        }
        Optional<ErrorGroup> found = groupRepository.findById(fingerprint);
        if (found.isEmpty()) {
            return ToolResult.failure("No error group has the fingerprint " + fingerprint + ".");
        }
        ErrorGroup group = found.get();

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("fingerprint", group.getFingerprint());
        output.put("appName", group.getAppName());
        output.put("exceptionClass", group.getExceptionClass());
        output.put("status", ToolJson.value(group.getStatus()));
        output.put("occurrences", group.getOccurrences());
        output.put("firstSeen", ToolJson.value(group.getFirstSeen()));
        output.put("lastSeen", ToolJson.value(group.getLastSeen()));
        eventRepository.findFirstByFingerprintOrderByOccurredAtDesc(fingerprint)
                .ifPresent(event -> output.put("latestEvent", latestEvent(event)));
        insightRepository.findByFingerprint(fingerprint)
                .ifPresent(insight -> output.put("insight", insight(insight)));
        return ToolResult.success(json.write(output), group.getExceptionClass() + " in " + group.getAppName());
    }

    private static Map<String, Object> latestEvent(ErrorEvent event) {
        Map<String, Object> latest = new LinkedHashMap<>();
        latest.put("occurredAt", ToolJson.value(event.getOccurredAt()));
        latest.put("component", event.getComponent());
        latest.put("message", ToolJson.value(event.getMessage()));
        latest.put("stackTrace", event.getStackTrace().lines()
                .limit(STACK_TRACE_LINES)
                .collect(Collectors.joining("\n")));
        return latest;
    }

    private static Map<String, Object> insight(AiInsight insight) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("summary", insight.getSummary());
        result.put("rootCause", insight.getRootCause());
        result.put("suggestedFix", insight.getSuggestedFix());
        result.put("severity", ToolJson.value(insight.getSeverity()));
        result.put("confidence", insight.getConfidence());
        return result;
    }
}
