package com.krikbuzz.backend.ai;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks an AI-written commentary line against the facts we gave the model.
 * Rule: every number in the line must also appear in the facts. If not, we do not trust the line.
 */
public final class CommentaryValidator {

    static final int MAX_WORDS = 25;
    static final int MAX_CHARS = 200;

    private static final Pattern NUMBER = Pattern.compile("\\d+");
    // Number words the digit check cannot see. Not complete, just a safety net.
    private static final Set<String> BANNED_WORDS = Set.of("fifty", "hundred", "century", "half-century", "ton");

    private CommentaryValidator() {
    }

    /** All digit groups found in the facts, e.g. "over 4.2, runs 6" gives 4, 2, 6. */
    static Set<String> numbersIn(String facts) {
        Set<String> found = new HashSet<>();
        Matcher m = NUMBER.matcher(facts == null ? "" : facts);
        while (m.find()) {
            found.add(m.group());
        }
        return found;
    }

    public static boolean isAcceptable(String text, String facts) {
        if (text == null) {
            return false;
        }
        String line = text.trim();
        if (line.isEmpty() || line.length() > MAX_CHARS || line.contains("\n")) {
            return false;
        }
        if (line.split("\\s+").length > MAX_WORDS) {
            return false;
        }
        Set<String> allowed = numbersIn(facts);
        Matcher m = NUMBER.matcher(line);
        while (m.find()) {
            if (!allowed.contains(m.group())) {
                return false;          // the model invented a number
            }
        }
        for (String word : line.toLowerCase().split("[^a-z-]+")) {
            if (BANNED_WORDS.contains(word)) {
                return false;
            }
        }
        return true;
    }
}