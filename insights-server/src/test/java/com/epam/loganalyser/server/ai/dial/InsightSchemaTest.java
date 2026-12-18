package com.epam.loganalyser.server.ai.dial;

import com.epam.loganalyser.server.domain.Severity;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class InsightSchemaTest {

    private final JsonNode schema = InsightSchema.definition().schema();

    @Test
    void isStrictModeCompatible() {
        assertThat(schema.get("type").asText()).isEqualTo("object");
        assertThat(schema.get("additionalProperties").asBoolean(true)).isFalse();
        assertThat(names(schema.get("required"))).containsExactlyInAnyOrderElementsOf(fieldNames(schema.get("properties")));
    }

    @Test
    void describesTheKeysThePromptAsksFor() {
        assertThat(fieldNames(schema.get("properties")))
                .containsExactly("summary", "rootCause", "suggestedFix", "severity", "confidence");
        assertThat(schema.at("/properties/confidence/type").asText()).isEqualTo("number");
    }

    @Test
    void severityEnumMatchesTheDomainEnum() {
        assertThat(names(schema.at("/properties/severity/enum")))
                .containsExactlyElementsOf(Arrays.stream(Severity.values()).map(Enum::name).toList());
    }

    private static List<String> fieldNames(JsonNode node) {
        List<String> names = new ArrayList<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private static List<String> names(JsonNode array) {
        List<String> names = new ArrayList<>();
        array.forEach(item -> names.add(item.asText()));
        return names;
    }
}
