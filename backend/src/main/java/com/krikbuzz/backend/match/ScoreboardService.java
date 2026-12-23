package com.krikbuzz.backend.match;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Computes the scoreboard from a list of balls. A pure function: no database, no side effects. */
@Service
public class ScoreboardService {

    private static final int MAX_WICKETS = 10;

    /**
     * Scoreboard of the LATEST innings found in the list. The caller passes only the balls of the
     * current cycle (the demo match loops, so older cycles must be filtered out before calling).
     */
    public Scoreboard computeScoreboard(List<Ball> balls, int oversLimit) {
        if (balls.isEmpty()) {
            return new Scoreboard(1, 0, 0, 0, formatOvers(0), 0.0, 0,
                    List.of(), Map.of(), Map.of(), false);
        }

        int innings = balls.stream().mapToInt(Ball::innings).max().getAsInt();
        // Sort by seq so the result never depends on the order the balls arrived in.
        List<Ball> inningsBalls = balls.stream()
                .filter(b -> b.innings() == innings)
                .sorted(Comparator.comparingLong(Ball::seq))
                .toList();

        int runs = 0;
        int extras = 0;
        int wickets = 0;
        int legalBalls = 0;
        Map<String, int[]> batters = new LinkedHashMap<>(); // [runs, ballsFaced, fours, sixes]
        Map<String, int[]> bowlers = new LinkedHashMap<>(); // [legalBalls, runsConceded, wickets]

        for (Ball b : inningsBalls) {
            // Team total = runs off the bat + extras. A wide adds a run but is NOT a legal ball.
            runs += b.runs() + b.extras();
            extras += b.extras();
            if (b.wicket()) {
                wickets++;
            }
            if (b.isLegal()) {
                legalBalls++;
            }

            int[] bat = batters.computeIfAbsent(b.batter(), k -> new int[4]);
            bat[0] += b.runs();
            if (!"wide".equals(b.extraType())) {
                bat[1]++; // a batter does not "face" a wide
            }
            if (b.runs() == 4) {
                bat[2]++;
            }
            if (b.runs() == 6) {
                bat[3]++;
            }

            int[] bowl = bowlers.computeIfAbsent(b.bowler(), k -> new int[3]);
            if (b.isLegal()) {
                bowl[0]++;
            }
            // Wides and no-balls are charged to the bowler; byes and leg-byes are not.
            bowl[1] += b.runs() + (chargedToBowler(b.extraType()) ? b.extras() : 0);
            if (b.wicket() && !isRunOut(b.wicketType())) {
                bowl[2]++; // a run out is not the bowler's wicket
            }
        }

        // Run rate uses legal balls only. With no legal ball yet it is 0 (no divide by zero).
        double runRate = legalBalls == 0 ? 0.0 : round2(runs / (legalBalls / 6.0));

        int lastOver = inningsBalls.get(inningsBalls.size() - 1).over();
        List<Ball> currentOver = inningsBalls.stream().filter(b -> b.over() == lastOver).toList();

        Map<String, Scoreboard.BatterStats> batterStats = new LinkedHashMap<>();
        batters.forEach((name, s) -> batterStats.put(name, new Scoreboard.BatterStats(s[0], s[1], s[2], s[3])));
        Map<String, Scoreboard.BowlerStats> bowlerStats = new LinkedHashMap<>();
        bowlers.forEach((name, s) ->
                bowlerStats.put(name, new Scoreboard.BowlerStats(s[0], formatOvers(s[0]), s[1], s[2])));

        boolean inningsOver = wickets >= MAX_WICKETS || legalBalls >= oversLimit * 6;

        return new Scoreboard(innings, runs, wickets, legalBalls, formatOvers(legalBalls), runRate,
                extras, currentOver, batterStats, bowlerStats, inningsOver);
    }

    /** 27 legal balls -> "4.3" (4 complete overs and 3 balls). */
    static String formatOvers(int legalBalls) {
        return (legalBalls / 6) + "." + (legalBalls % 6);
    }

    private static boolean chargedToBowler(String extraType) {
        return "wide".equals(extraType) || "noball".equals(extraType);
    }

    private static boolean isRunOut(String wicketType) {
        return wicketType != null && wicketType.replaceAll("[ _-]", "").equalsIgnoreCase("runout");
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}