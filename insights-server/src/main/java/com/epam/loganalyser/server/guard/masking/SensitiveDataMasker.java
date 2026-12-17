package com.epam.loganalyser.server.guard.masking;

import org.springframework.stereotype.Component;

import java.util.regex.Matcher;

/**
 * Replaces emails, tokens, keys, passwords and card numbers with placeholders before text is sent to an AI model.
 *
 * <p>Pattern-based masking reduces the risk of leaking personal data and secrets; it cannot remove it.
 * Raw values stay in the database: this masks what leaves the system, not what is stored.
 */
@Component
public class SensitiveDataMasker {

    public static final String EMAIL = "[EMAIL]";
    public static final String SECRET = "[SECRET]";
    public static final String CARD_NUMBER = "[CARD_NUMBER]";

    public MaskedText mask(String text) {
        if (text == null || text.isEmpty()) {
            return new MaskedText(text, 0);
        }
        String masked = text;
        int replacements = 0;
        for (MaskingRule rule : MaskingRule.values()) {
            Matcher matcher = rule.pattern.matcher(masked);
            StringBuilder result = new StringBuilder(masked.length());
            while (matcher.find()) {
                String replacement = rule.replacement.apply(matcher);
                if (replacement != null) {
                    matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
                    replacements++;
                }
            }
            matcher.appendTail(result);
            masked = result.toString();
        }
        return new MaskedText(masked, replacements);
    }
}
