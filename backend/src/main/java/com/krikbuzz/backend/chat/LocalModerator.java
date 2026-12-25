package com.krikbuzz.backend.chat;

import java.util.Set;
import org.springframework.stereotype.Component;

/** First, cheap moderation layer: a blocklist. No network, so it also works when the AI is down. */
@Component
public class LocalModerator {

    private static final Set<String> BLOCKED = Set.of(
            "fuck", "fucker", "fucking", "shit", "bitch", "bastard", "asshole", "slut",
            "madarchod", "behenchod", "bhosdike", "bhosdika", "chutiya", "gandu", "harami");

    /** Only long words are also searched inside the text with spaces removed (few false hits). */
    private static final int SQUASH_MIN_LENGTH = 7;

    public boolean isBlocked(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String plain = normalise(text);
        for (String token : plain.split(" +")) {
            if (BLOCKED.contains(token)) {
                return true;                    // a whole word matches: "shit" yes, "mishit" no
            }
        }
        String squashed = plain.replace(" ", "");
        for (String word : BLOCKED) {
            if (word.length() >= SQUASH_MIN_LENGTH && squashed.contains(word)) {
                return true;                    // "m a d a r c h o d"
            }
        }
        return false;
    }

    /** Lower case, common digit/symbol tricks turned into letters, everything else into a space. */
    private static String normalise(String text) {
        StringBuilder sb = new StringBuilder();
        for (char c : text.toLowerCase().toCharArray()) {
            switch (c) {
                case '0' -> sb.append('o');
                case '1' -> sb.append('i');
                case '3' -> sb.append('e');
                case '4', '@' -> sb.append('a');
                case '5', '$' -> sb.append('s');
                case '7' -> sb.append('t');
                default -> sb.append(Character.isLetter(c) ? c : ' ');
            }
        }
        return sb.toString();
    }
}