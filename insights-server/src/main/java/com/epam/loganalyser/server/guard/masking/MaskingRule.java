package com.epam.loganalyser.server.guard.masking;

import java.util.function.Function;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

/**
 * One kind of sensitive value and how to mask it. Rules run in declaration order, most specific first, so a
 * JWT inside a {@code password=} pair is counted once.
 */
enum MaskingRule {

    PRIVATE_KEY(
            "-----BEGIN [A-Z ]*PRIVATE KEY-----.*?-----END [A-Z ]*PRIVATE KEY-----",
            Pattern.DOTALL,
            match -> SensitiveDataMasker.SECRET),

    /** {@code Authorization: Basic ...} and similar headers; keeps the header name. */
    AUTHORIZATION_HEADER(
            "\\b(authorization\\s*[=:]\\s*)(?:(?:basic|bearer|digest|token)\\s+)?[^\\s,;\"']+",
            Pattern.CASE_INSENSITIVE,
            match -> isPlaceholder(match.group().substring(match.group(1).length()))
                    ? null
                    : match.group(1) + SensitiveDataMasker.SECRET),

    JWT(
            "\\beyJ[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]+",
            0,
            match -> SensitiveDataMasker.SECRET),

    /** Long enough that "Bearer authentication failed" is not masked. */
    BEARER_TOKEN(
            "\\b(bearer\\s+)[A-Za-z0-9._~+/-]{16,}=*",
            Pattern.CASE_INSENSITIVE,
            match -> match.group(1) + SensitiveDataMasker.SECRET),

    /** AWS access keys, GitHub, Slack, Google and OpenAI-style API keys. */
    CLOUD_KEY(
            "\\b(?:(?:AKIA|ASIA)[0-9A-Z]{16}"
                    + "|gh[pousr]_[A-Za-z0-9]{36,}"
                    + "|xox[abposr]-[A-Za-z0-9-]{10,}"
                    + "|AIza[0-9A-Za-z_-]{35}"
                    + "|sk-[A-Za-z0-9_-]{20,})",
            0,
            match -> SensitiveDataMasker.SECRET),

    /** {@code password=...}, {@code "api_key": "..."} and similar pairs; keeps the key. */
    KEY_VALUE_SECRET(
            "(\\b(?:password|passwd|pwd|passphrase|secret|client[_-]?secret|api[_-]?key|access[_-]?key"
                    + "|secret[_-]?key|private[_-]?key|access[_-]?token|refresh[_-]?token|auth[_-]?token"
                    + "|id[_-]?token|session[_-]?id)\\b\"?\\s*[=:]\\s*)"
                    + "(\"[^\"]*\"|'[^']*'|[^\\s,;&\"'}]+)",
            Pattern.CASE_INSENSITIVE,
            match -> isPlaceholder(match.group(2))
                    ? null
                    : match.group(1) + quoteLike(match.group(2), SensitiveDataMasker.SECRET)),

    EMAIL(
            "\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b",
            0,
            match -> SensitiveDataMasker.EMAIL),

    /**
     * 13 to 19 digits, optionally grouped by spaces or dashes, that pass the Luhn check. The check keeps most
     * order numbers and timestamps unmasked.
     */
    CARD_NUMBER(
            "(?<![\\d-])\\d(?:[ -]?\\d){12,18}(?![\\d-])",
            0,
            match -> LuhnCheck.isValid(match.group()) ? SensitiveDataMasker.CARD_NUMBER : null);

    final Pattern pattern;

    /** Returns the replacement for a match, or {@code null} to leave the match unchanged. */
    final Function<MatchResult, String> replacement;

    MaskingRule(String regex, int flags, Function<MatchResult, String> replacement) {
        this.pattern = Pattern.compile(regex, flags);
        this.replacement = replacement;
    }

    /**
     * So masking already masked text changes nothing and counts nothing. "Starts with" because a value can run
     * into following punctuation, as in {@code (api_key=[SECRET])}.
     */
    private static boolean isPlaceholder(String value) {
        String unquoted = value.strip().replaceFirst("^[\"']", "");
        return unquoted.startsWith(SensitiveDataMasker.SECRET)
                || unquoted.startsWith(SensitiveDataMasker.EMAIL)
                || unquoted.startsWith(SensitiveDataMasker.CARD_NUMBER);
    }

    private static String quoteLike(String original, String placeholder) {
        if (original.length() >= 2 && (original.startsWith("\"") || original.startsWith("'"))) {
            char quote = original.charAt(0);
            return quote + placeholder + quote;
        }
        return placeholder;
    }

    /** The Luhn checksum used by payment card numbers. */
    static final class LuhnCheck {

        private LuhnCheck() {
        }

        static boolean isValid(String candidate) {
            String digits = candidate.replaceAll("[ -]", "");
            int sum = 0;
            boolean doubleIt = false;
            for (int i = digits.length() - 1; i >= 0; i--) {
                int digit = digits.charAt(i) - '0';
                if (doubleIt) {
                    digit *= 2;
                    if (digit > 9) {
                        digit -= 9;
                    }
                }
                sum += digit;
                doubleIt = !doubleIt;
            }
            return sum % 10 == 0;
        }
    }
}
