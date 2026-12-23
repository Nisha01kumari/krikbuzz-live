package com.krikbuzz.backend.match;

import java.util.List;
import java.util.Map;

/** The score of one innings, computed from its balls. */
public record Scoreboard(
        int innings,
        int runs,
        int wickets,
        int legalBalls,
        String overs,
        double runRate,
        int extras,
        List<Ball> currentOver,
        Map<String, BatterStats> batters,
        Map<String, BowlerStats> bowlers,
        boolean isInningsOver) {

    public record BatterStats(int runs, int balls, int fours, int sixes) {
    }

    public record BowlerStats(int legalBalls, String overs, int runsConceded, int wickets) {
    }
}