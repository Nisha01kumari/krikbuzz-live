package com.krikbuzz.backend.chat;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * First, cheap moderation layer: a blocklist. No network, so it also works when the AI is down.
 * It catches: whole words, repeated letters (fuuuck), digit/symbol tricks (sh1t, a$$hole),
 * masked letters (f*ck) and spaced-out letters (f u c k). It matches whole words only, so
 * cricket words like "mishit" or "this hit" are never blocked.
 */
@Component
public class LocalModerator {

    private static final List<String> WORDS = List.of(
            "fuck", "fucked", "fucker", "fucking", "motherfucker", "fck", "fuk",
            "shit", "shitty", "bitch", "bitches", "bastard", "asshole", "assholes",
            "slut", "whore", "cunt",
            "madarchod", "behenchod", "bhenchod", "behnchod", "bhosdike", "bhosdika", "bsdk",
            "chutiya", "gandu", "harami", "randi");

    private static final Pattern REPEATS = Pattern.compile("(.)\\1+");

    /** Blocklist after collapsing repeated letters, so "fuuuck" and "fuck" compare equal. */
    private static final Set<String> BLOCKED =
            WORDS.stream().map(LocalModerator::collapse).collect(Collectors.toSet());

    public boolean isBlocked(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        // Two readings: with digit/symbol tricks turned into letters, and without (so "@name" is safe).
        return check(normalise(text, true)) || check(normalise(text, false));
    }

    private static boolean check(String normalised) {
        StringBuilder run = new StringBuilder();             // consecutive single letters: "f u c k"
        for (String token : normalised.trim().split(" +")) {
            if (token.length() == 1) {
                run.append(token);
                continue;
            }
            if (runIsBlocked(run.toString())) {
                return true;
            }
            run.setLength(0);
            if (matches(token)) {
                return true;
            }
        }
        return runIsBlocked(run.toString());
    }

    private static boolean runIsBlocked(String run) {
        String s = collapse(run);
        if (s.isEmpty()) {
            return false;
        }
        if (matches(s)) {
            return true;
        }
        if (s.length() >= 4) {                                // "i f u c k" becomes "ifuck"
            for (String bad : BLOCKED) {
                if (bad.length() >= 4 && s.contains(bad)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whole-word match. A '*' stands for any one letter: "f*ck" matches "fuck". */
    private static boolean matches(String token) {
        String w = collapse(token);
        if (BLOCKED.contains(w)) {
            return true;
        }
        if (w.indexOf('*') >= 0) {
            for (String bad : BLOCKED) {
                if (bad.length() == w.length() && sameWithMask(w, bad)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean sameWithMask(String masked, String word) {
        for (int i = 0; i < masked.length(); i++) {
            char c = masked.charAt(i);
            if (c != '*' && c != word.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    private static String collapse(String s) {
        return REPEATS.matcher(s).replaceAll("$1");
    }

    /** Lower case. Letters and '*' stay, everything else becomes a space; digit tricks only if leet. */
    private static String normalise(String text, boolean leet) {
        StringBuilder sb = new StringBuilder();
        for (char c : text.toLowerCase().toCharArray()) {
            if (Character.isLetter(c) || c == '*') {
                sb.append(c);
            } else if (leet) {
                switch (c) {
                    case '0' -> sb.append('o');
                    case '1' -> sb.append('i');
                    case '3' -> sb.append('e');
                    case '4', '@' -> sb.append('a');
                    case '5', '$' -> sb.append('s');
                    case '7' -> sb.append('t');
                    default -> sb.append(' ');
                }
            } else {
                sb.append(' ');
            }
        }
        return sb.toString();
    }
}