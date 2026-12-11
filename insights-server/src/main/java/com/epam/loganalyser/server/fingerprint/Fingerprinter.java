package com.epam.loganalyser.server.fingerprint;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Computes a stable identifier for an error type.
 *
 * <p>The fingerprint covers the app, the exception class and the top stack frames without line numbers,
 * so the same bug still groups together after unrelated code moves it to another line. The exception
 * message is left out because it usually contains IDs that differ per occurrence.
 */
@Component
public class Fingerprinter {

    static final int FRAME_COUNT = 5;
    static final int LENGTH = 16;

    private static final Pattern FRAME_LOCATION = Pattern.compile("\\(.*\\)$");
    private static final Pattern LAMBDA_ID = Pattern.compile("\\$\\$Lambda[^.]*");

    public String fingerprint(String appName, String exceptionClass, String stackTrace) {
        String frames = stackTrace == null ? "" : stackTrace.lines()
                .map(String::strip)
                .filter(line -> line.startsWith("at "))
                .limit(FRAME_COUNT)
                .map(Fingerprinter::normalizeFrame)
                .collect(Collectors.joining("\n"));
        return sha256(appName + "\n" + exceptionClass + "\n" + frames).substring(0, LENGTH);
    }

    private static String normalizeFrame(String frame) {
        String withoutLocation = FRAME_LOCATION.matcher(frame).replaceFirst("");
        return LAMBDA_ID.matcher(withoutLocation).replaceAll("\\$\\$Lambda");
    }

    private static String sha256(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
