package com.krikbuzz.backend.ask;

import com.krikbuzz.backend.match.Ball;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Step B: every number in an answer is computed here, from the recorded balls. Never by the AI. */
final class MatchStats {

    record Score(int innings, int runs, int wickets, int legalBalls) {
        String overs() {
            return (legalBalls / 6) + "." + (legalBalls % 6);
        }
    }

    record Leader(List<String> names, int value) {
    }

    record OverInfo(int overNumber, int innings, int runs, int wickets, int legalBalls) {
    }

    private MatchStats() {
    }

    static List<Ball> bySeq(List<Ball> balls) {
        List<Ball> copy = new ArrayList<>(balls);
        copy.sort(Comparator.comparingLong(Ball::seq));
        return copy;
    }

    /** Score of the latest innings. */
    static Optional<Score> currentScore(List<Ball> balls) {
        if (balls.isEmpty()) {
            return Optional.empty();
        }
        int innings = balls.stream().mapToInt(Ball::innings).max().getAsInt();
        int runs = 0;
        int wickets = 0;
        int legal = 0;
        for (Ball b : balls) {
            if (b.innings() == innings) {
                runs += b.runs() + b.extras();
                if (b.wicket()) {
                    wickets++;
                }
                if (b.isLegal()) {
                    legal++;
                }
            }
        }
        return Optional.of(new Score(innings, runs, wickets, legal));
    }

    /** Only runs off the bat count for the batter. Byes, leg byes and wides do not. */
    static Optional<Leader> topScorer(List<Ball> balls) {
        Map<String, Integer> runs = new HashMap<>();
        for (Ball b : balls) {
            runs.merge(b.batter(), b.runs(), Integer::sum);
        }
        return leader(runs);
    }

    /** A run out is not credited to the bowler. */
    static Optional<Leader> topWicketTaker(List<Ball> balls) {
        Map<String, Integer> wickets = new HashMap<>();
        for (Ball b : balls) {
            if (b.wicket() && !isRunOut(b)) {
                wickets.merge(b.bowler(), 1, Integer::sum);
            }
        }
        return leader(wickets);
    }

    static long fours(List<Ball> balls) {
        return balls.stream().filter(b -> b.runs() == 4).count();
    }

    static long sixes(List<Ball> balls) {
        return balls.stream().filter(b -> b.runs() == 6).count();
    }

    /** The last n balls, oldest first. */
    static List<Ball> lastBalls(List<Ball> sorted, int n) {
        int from = Math.max(0, sorted.size() - n);
        return sorted.subList(from, sorted.size());
    }

    /** Short code for one ball: 1, 0, 4, W, Wd, Nb+2, B1, Lb1. */
    static String token(Ball b) {
        if (b.wicket()) {
            return "W";
        }
        String type = b.extraType() == null ? "none" : b.extraType();
        return switch (type) {
            case "wide" -> "Wd";
            case "noball" -> b.runs() > 0 ? "Nb+" + b.runs() : "Nb";
            case "bye" -> "B" + b.extras();
            case "legbye" -> "Lb" + b.extras();
            default -> String.valueOf(b.runs());
        };
    }

    /** Summary of one over of the latest innings. overNumber is 1-based, 0 means the latest over. */
    static Optional<OverInfo> overSummary(List<Ball> sorted, int overNumber) {
        Optional<Score> score = currentScore(sorted);
        if (score.isEmpty()) {
            return Optional.empty();
        }
        int innings = score.get().innings();
        int overIndex = overNumber > 0 ? overNumber - 1 : lastOverIndex(sorted, innings);
        int runs = 0;
        int wickets = 0;
        int legal = 0;
        int found = 0;
        for (Ball b : sorted) {
            if (b.innings() == innings && b.over() == overIndex) {
                found++;
                runs += b.runs() + b.extras();
                if (b.wicket()) {
                    wickets++;
                }
                if (b.isLegal()) {
                    legal++;
                }
            }
        }
        if (found == 0) {
            return Optional.empty();
        }
        return Optional.of(new OverInfo(overIndex + 1, innings, runs, wickets, legal));
    }

    private static int lastOverIndex(List<Ball> sorted, int innings) {
        int last = 0;
        for (Ball b : sorted) {
            if (b.innings() == innings) {
                last = b.over();
            }
        }
        return last;
    }

    private static boolean isRunOut(Ball b) {
        return b.wicketType() != null && b.wicketType().toLowerCase(Locale.ROOT).contains("run");
    }

    /** The highest value, with every name that shares it. Nothing if the best value is 0. */
    private static Optional<Leader> leader(Map<String, Integer> values) {
        int max = values.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        if (max <= 0) {
            return Optional.empty();
        }
        List<String> names = values.entrySet().stream()
                .filter(e -> e.getValue() == max)
                .map(Map.Entry::getKey)
                .sorted()
                .toList();
        return Optional.of(new Leader(names, max));
    }
}