package com.krikbuzz.backend.prediction;

import java.util.List;

/** The scoring rules, kept free of the database so they are easy to test. */
public final class ScoringRules {

    static final int EXACT_POINTS = 10;
    static final int ADJACENT_POINTS = 3;
    private static final List<String> ORDER = List.of("0-5", "6-10", "11+");

    private ScoringRules() {
    }

    /** Which bucket do these runs fall into? */
    public static String bucketOf(int runs) {
        if (runs <= 5) {
            return "0-5";
        }
        if (runs <= 10) {
            return "6-10";
        }
        return "11+";
    }

    /** 10 for the same bucket, 3 for a neighbouring bucket, 0 for anything else. */
    public static int points(String predicted, String actual) {
        int a = ORDER.indexOf(predicted);
        int b = ORDER.indexOf(actual);
        if (a < 0 || b < 0) {
            return 0;
        }
        int gap = Math.abs(a - b);
        if (gap == 0) {
            return EXACT_POINTS;
        }
        if (gap == 1) {
            return ADJACENT_POINTS;
        }
        return 0;
    }
}