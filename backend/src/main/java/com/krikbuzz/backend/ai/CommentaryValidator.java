package com.krikbuzz.backend.ai;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks an AI-written commentary line against the facts we gave the model.
 * 1) Every number in the line must also appear in the facts.
 * 2) Score-like text ("8 for 1", "8/1") is never allowed, the model is not given a total.
 * 3) Claims must match the facts: no talk of a wicket if wicket is "no", no talk of extras if
 *    extra is "none", no boundary words unless the ball went for 4 or 6.
 * If any check fails we do not trust the line and use the template instead.
 */
public final class CommentaryValidator {

    static final int MAX_WORDS = 25;
    static final int MAX_CHARS = 200;

    private static final Pattern NUMBER = Pattern.compile("\\d+");
    private static final Pattern SCORE_LIKE = Pattern.compile("\\d+\\s*(/|for)\\s*\\d+", Pattern.CASE_INSENSITIVE);
    private static final Pattern RUNS_IN_FACTS = Pattern.compile("runs off the bat: (\\d+)");

    // Stats and milestones the model could invent. Not complete, just a safety net.
    private static final Set<String> BANNED_WORDS = Set.of(
            "fifty", "hundred", "century", "half-century", "ton",
            "total", "partnership", "career", "average", "record", "milestone");
    private static final Set<String> WICKET_WORDS = Set.of("wicket", "wickets", "dismissed", "lbw", "stumped");
    private static final Set<String> EXTRA_WORDS = Set.of(
            "extra", "extras", "wide", "wides", "no-ball", "noball", "bye", "byes", "leg-bye", "legbye");
    private static final Set<String> BOUNDARY_WORDS = Set.of(
            "boundary", "four", "fours", "six", "sixes", "maximum");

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
        String f = facts == null ? "" : facts;
        String line = text.trim();
        if (line.isEmpty() || line.length() > MAX_CHARS || line.contains("\n")) {
            return false;
        }
        if (line.split("\\s+").length > MAX_WORDS) {
            return false;
        }
        if (SCORE_LIKE.matcher(line).find()) {
            return false;              // "8 for 1" or "8/1": we never gave the model a score
        }
        Set<String> allowed = numbersIn(f);
        Matcher m = NUMBER.matcher(line);
        while (m.find()) {
            if (!allowed.contains(m.group())) {
                return false;          // the model invented a number
            }
        }

        boolean noWicket = f.contains("wicket: no");
        boolean noExtra = f.contains("extra: none");
        boolean boundaryBall = isBoundary(f);
        for (String word : line.toLowerCase().split("[^a-z-]+")) {
            if (BANNED_WORDS.contains(word)) {
                return false;
            }
            if (noWicket && WICKET_WORDS.contains(word)) {
                return false;          // claims a wicket that did not happen
            }
            if (noExtra && EXTRA_WORDS.contains(word)) {
                return false;          // claims an extra that did not happen
            }
            if (!boundaryBall && BOUNDARY_WORDS.contains(word)) {
                return false;          // claims a boundary on a ball that was not a 4 or 6
            }
        }
        return true;
    }

    private static boolean isBoundary(String facts) {
        Matcher m = RUNS_IN_FACTS.matcher(facts);
        if (!m.find()) {
            return false;
        }
        int runs = Integer.parseInt(m.group(1));
        return runs == 4 || runs == 6;
    }
}