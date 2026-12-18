package com.epam.loganalyser.server.ask.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs {@code find_similar_errors} against H2 with the real schema and seed data, because its LIKE query with an
 * escape clause cannot be checked with mocked repositories.
 */
@DataJpaTest
@Import({FindSimilarErrorsTool.class, FindSimilarErrorsToolDatabaseTest.Json.class})
class FindSimilarErrorsToolDatabaseTest {

    /** Seeded: inventory-service ArrayIndexOutOfBoundsException, top app frame StockAllocator.allocate. */
    private static final String STOCK_GROUP = "bcf1d57524fd83ff";
    /** Seeded: inventory-service optimistic lock failure; shares the frame InventoryService.reserve. */
    private static final String LOCK_GROUP = "9ea0ab3173c9f291";
    private static final String NPE_GROUP = "8ae08cc2ae60f43f";
    private static final String RESERVE_FRAME = "com.shop.inventory.service.InventoryService.reserve";

    @TestConfiguration
    static class Json {

        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }
    }

    @Autowired
    private FindSimilarErrorsTool tool;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void findsGroupsThatShareAFrame() throws Exception {
        ToolResult result = tool.execute(objectMapper.readTree("{\"frame\":\"" + RESERVE_FRAME + "\"}"));

        assertThat(result.success()).isTrue();
        assertThat(fingerprints(result)).containsExactlyInAnyOrder(STOCK_GROUP, LOCK_GROUP);
        assertThat(reasonsOf(result, STOCK_GROUP)).contains("same application frame");
    }

    @Test
    void aFrameMatchesTheWholeMethodNameOnly() throws Exception {
        // "reserv" is a prefix of "reserve" but not a frame of its own
        ToolResult result = tool.execute(objectMapper.readTree(
                "{\"frame\":\"com.shop.inventory.service.InventoryService.reserv\"}"));

        assertThat(fingerprints(result)).isEmpty();
    }

    @Test
    void findsGroupsWithTheSameExceptionClass() throws Exception {
        ToolResult result = tool.execute(objectMapper.readTree("{\"exception_class\":\"java.lang.NullPointerException\"}"));

        assertThat(fingerprints(result)).containsExactly(NPE_GROUP);
        assertThat(reasonsOf(result, NPE_GROUP)).containsExactly("same exception class");
    }

    @Test
    void neverReturnsTheSourceGroupItself() throws Exception {
        // The stock group matches its own class and frame; nothing else in the seed data shares either
        ToolResult result = tool.execute(objectMapper.readTree("{\"fingerprint\":\"" + STOCK_GROUP + "\"}"));

        assertThat(result.success()).isTrue();
        assertThat(fingerprints(result)).doesNotContain(STOCK_GROUP);
    }

    @Test
    void likeWildcardsInAFrameAreMatchedAsPlainText() throws Exception {
        ToolResult percent = tool.execute(objectMapper.readTree("{\"frame\":\"com.shop.%\"}"));
        ToolResult underscore = tool.execute(objectMapper.readTree(
                "{\"frame\":\"com.shop.inventory.service.InventoryService_reserve\"}"));

        assertThat(fingerprints(percent)).isEmpty();
        assertThat(fingerprints(underscore)).isEmpty();
    }

    @Test
    void includesTheInsightOfAMatchWhenThereIsOne() throws Exception {
        ToolResult result = tool.execute(objectMapper.readTree("{\"frame\":\"" + RESERVE_FRAME + "\"}"));

        JsonNode stock = byFingerprint(result, STOCK_GROUP);
        assertThat(stock.has("summary")).as("the stock group is analysed in the seed data").isTrue();
        assertThat(stock.get("suggestedFix").asText()).isNotBlank();
        assertThat(byFingerprint(result, LOCK_GROUP).has("summary"))
                .as("the lock group is NEW in the seed data").isFalse();
    }

    private List<String> fingerprints(ToolResult result) throws Exception {
        List<String> fingerprints = new ArrayList<>();
        objectMapper.readTree(result.content()).get("similar")
                .forEach(group -> fingerprints.add(group.get("fingerprint").asText()));
        return fingerprints;
    }

    private JsonNode byFingerprint(ToolResult result, String fingerprint) throws Exception {
        for (JsonNode group : objectMapper.readTree(result.content()).get("similar")) {
            if (group.get("fingerprint").asText().equals(fingerprint)) {
                return group;
            }
        }
        throw new AssertionError("No similar group " + fingerprint + " in " + result.content());
    }

    private List<String> reasonsOf(ToolResult result, String fingerprint) throws Exception {
        List<String> reasons = new ArrayList<>();
        byFingerprint(result, fingerprint).get("matchReasons").forEach(reason -> reasons.add(reason.asText()));
        return reasons;
    }
}
