package com.epam.loganalyser.server.eval;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * Loads the golden set of known errors from {@code src/test/resources/evals/golden-errors.json}.
 */
public final class GoldenSet {

    public static final String RESOURCE = "/evals/golden-errors.json";

    private GoldenSet() {
    }

    public static List<GoldenCase> load() {
        ObjectMapper mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        try (InputStream in = GoldenSet.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Golden set not found on the classpath: " + RESOURCE);
            }
            return List.copyOf(mapper.readValue(in, File.class).cases());
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the golden set " + RESOURCE, e);
        }
    }

    private record File(String description, List<GoldenCase> cases) {
    }
}
