package com.epam.loganalyser.server.fingerprint;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Reads frames from a Java stack trace, without line numbers, so the same code location compares equal after
 * unrelated edits move it.
 *
 * <p>Deliberately separate from {@link Fingerprinter}: fingerprints are stored, so its frame format must never
 * change, while this one may.
 */
public final class StackFrames {

    private static final Pattern FRAME_LOCATION = Pattern.compile("\\(.*\\)$");
    private static final Pattern LAMBDA_ID = Pattern.compile("\\$\\$Lambda[^.]*");

    /** JDK, framework and driver packages; the first frame outside them is where application code failed. */
    private static final List<String> LIBRARY_PREFIXES = List.of(
            "java.", "javax.", "jdk.", "sun.", "com.sun.", "jakarta.",
            "org.springframework.", "org.hibernate.", "org.apache.", "com.mysql.", "org.postgresql.", "org.h2.",
            "com.zaxxer.", "io.netty.", "reactor.", "com.fasterxml.");

    private StackFrames() {
    }

    /** Up to {@code limit} frames, top first, as {@code package.Class.method}. */
    public static List<String> frames(String stackTrace, int limit) {
        if (stackTrace == null) {
            return List.of();
        }
        return stackTrace.lines()
                .map(String::strip)
                .filter(line -> line.startsWith("at "))
                .limit(limit)
                .map(StackFrames::normalize)
                .toList();
    }

    /** The first frame that is not JDK, framework or driver code, for example {@code com.shop.Cart.total}. */
    public static Optional<String> firstApplicationFrame(String stackTrace) {
        return frames(stackTrace, Integer.MAX_VALUE).stream()
                .filter(frame -> LIBRARY_PREFIXES.stream().noneMatch(frame::startsWith))
                .findFirst();
    }

    static String normalize(String frameLine) {
        String frame = frameLine.startsWith("at ") ? frameLine.substring(3).strip() : frameLine.strip();
        // Module prefixes such as "java.base/" are not part of the class name
        int slash = frame.indexOf('/');
        if (slash >= 0 && slash < frame.indexOf('(')) {
            frame = frame.substring(slash + 1);
        }
        String withoutLocation = FRAME_LOCATION.matcher(frame).replaceFirst("");
        return LAMBDA_ID.matcher(withoutLocation).replaceAll("\\$\\$Lambda");
    }
}
