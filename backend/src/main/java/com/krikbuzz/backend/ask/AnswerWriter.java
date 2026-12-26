package com.krikbuzz.backend.ask;

import com.krikbuzz.backend.match.Ball;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/** Step C: turns the numbers from MatchStats into one sentence. A template, so no number can be invented. */
final class AnswerWriter {

    static final String REFUSAL = "I can only answer from this match's recorded balls. I don't have that data.";
    static final String NO_BALLS = "No balls have been recorded for this match yet.";
    static final int DEFAULT_LAST_BALLS = 6;
    static final int MAX_LAST_BALLS = 12;

    private AnswerWriter() {
    }

    static String write(Intent intent, int n, List<Ball> allBalls) {
        if (intent == Intent.UNSUPPORTED) {
            return REFUSAL;
        }
        if (allBalls.isEmpty()) {
            return NO_BALLS;
        }
        List<Ball> balls = MatchStats.bySeq(allBalls);
        MatchStats.Score score = MatchStats.currentScore(balls).orElseThrow();
        return switch (intent) {
            case TOP_SCORER -> MatchStats.topScorer(balls)
                    .map(l -> l.names().size() == 1
                            ? "Top scorer: " + l.names().get(0) + " with " + count(l.value(), "run", "runs") + "."
                            : "Top scorers (tied): " + String.join(" and ", l.names())
                                    + " with " + count(l.value(), "run", "runs") + " each.")
                    .orElse("Nobody has scored a run yet.");
            case TOP_WICKET_TAKER -> MatchStats.topWicketTaker(balls)
                    .map(l -> l.names().size() == 1
                            ? "Most wickets: " + l.names().get(0) + " with " + l.value() + "."
                            : "Most wickets (tied): " + String.join(" and ", l.names()) + " with " + l.value() + " each.")
                    .orElse("No bowler has taken a wicket yet.");
            case CURRENT_SCORE -> "Innings " + score.innings() + ": " + score.runs() + "/" + score.wickets()
                    + " after " + score.overs() + " overs.";
            case RUN_RATE -> score.legalBalls() == 0
                    ? "There is no run rate yet, no legal ball has been bowled in innings " + score.innings() + "."
                    : "Run rate in innings " + score.innings() + ": "
                            + String.format(Locale.ROOT, "%.2f", score.runs() * 6.0 / score.legalBalls())
                            + " runs per over (" + count(score.runs(), "run", "runs")
                            + " from " + score.overs() + " overs).";
            case WICKETS -> "Innings " + score.innings() + ": " + count(score.wickets(), "wicket", "wickets") + " down.";
            case BOUNDARIES_COUNT -> {
                long fours = MatchStats.fours(balls);
                long sixes = MatchStats.sixes(balls);
                yield "So far: " + count(fours, "four", "fours") + " and " + count(sixes, "six", "sixes")
                        + " (" + count(fours + sixes, "boundary", "boundaries") + ").";
            }
            case SIXES_COUNT -> "So far there " + (MatchStats.sixes(balls) == 1 ? "has been " : "have been ")
                    + count(MatchStats.sixes(balls), "six", "sixes") + ".";
            case LAST_N_BALLS -> {
                int wanted = n <= 0 ? DEFAULT_LAST_BALLS : Math.min(n, MAX_LAST_BALLS);
                List<Ball> last = MatchStats.lastBalls(balls, wanted);
                yield "Last " + count(last.size(), "ball", "balls") + " (oldest first): "
                        + last.stream().map(MatchStats::token).collect(Collectors.joining(", ")) + ".";
            }
            case OVER_SUMMARY -> {
                Optional<MatchStats.OverInfo> over = MatchStats.overSummary(balls, n);
                yield over.map(o -> "Over " + o.overNumber() + " of innings " + o.innings() + ": "
                                + count(o.runs(), "run", "runs") + " and " + count(o.wickets(), "wicket", "wickets")
                                + " from " + count(o.legalBalls(), "legal ball", "legal balls") + ".")
                        .orElse("There are no balls for over " + n + " in innings " + score.innings() + " yet.");
            }
            case UNSUPPORTED -> REFUSAL;
        };
    }

    private static String count(long n, String one, String many) {
        return n + " " + (n == 1 ? one : many);
    }
}