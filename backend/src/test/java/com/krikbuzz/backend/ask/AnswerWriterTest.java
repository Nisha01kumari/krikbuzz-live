package com.krikbuzz.backend.ask;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.krikbuzz.backend.match.Ball;
import java.util.List;
import org.junit.jupiter.api.Test;

class AnswerWriterTest {

    private static Ball ball(long seq, int innings, int over, String batter, String bowler, int runs,
                             String extraType, int extras, boolean legal, boolean wicket, String wicketType) {
        return new Ball("demo", seq, innings, over, 0, batter, bowler, runs, extraType, extras,
                legal, wicket, wicketType, 0L);
    }

    private static Ball hit(long seq, String batter, int runs) {
        return ball(seq, 1, 0, batter, "Starc", runs, "none", 0, true, false, null);
    }

    @Test
    void topScorerCountsOnlyRunsOffTheBat() {
        List<Ball> balls = List.of(
                hit(1, "Kohli", 4), hit(2, "Kohli", 6), hit(3, "Rohit", 1),
                ball(4, 1, 0, "Rohit", "Starc", 0, "bye", 4, true, false, null));
        assertEquals("Top scorer: Kohli with 10 runs.", AnswerWriter.write(Intent.TOP_SCORER, 0, balls));
    }

    @Test
    void aTieNamesBothBatters() {
        List<Ball> balls = List.of(hit(1, "Kohli", 4), hit(2, "Rohit", 4));
        assertEquals("Top scorers (tied): Kohli and Rohit with 4 runs each.",
                AnswerWriter.write(Intent.TOP_SCORER, 0, balls));
    }

    @Test
    void aRunOutIsNotCreditedToTheBowler() {
        List<Ball> balls = List.of(
                ball(1, 1, 0, "Kohli", "Starc", 0, "none", 0, true, true, "bowled"),
                ball(2, 1, 0, "Rohit", "Cummins", 0, "none", 0, true, true, "run out"));
        assertEquals("Most wickets: Starc with 1.", AnswerWriter.write(Intent.TOP_WICKET_TAKER, 0, balls));
    }

    @Test
    void currentScoreUsesTheLatestInningsAndCountsExtras() {
        List<Ball> balls = List.of(
                hit(1, "Kohli", 6),
                ball(2, 2, 0, "Smith", "Bumrah", 4, "none", 0, true, false, null),
                ball(3, 2, 0, "Smith", "Bumrah", 0, "wide", 1, false, false, null));
        assertEquals("Innings 2: 5/0 after 0.1 overs.", AnswerWriter.write(Intent.CURRENT_SCORE, 0, balls));
    }

    @Test
    void runRateIsRunsPerOver() {
        List<Ball> balls = List.of(hit(1, "A", 2), hit(2, "A", 2), hit(3, "A", 2),
                hit(4, "A", 2), hit(5, "A", 2), hit(6, "A", 2));
        assertEquals("Run rate in innings 1: 12.00 runs per over (12 runs from 1.0 overs).",
                AnswerWriter.write(Intent.RUN_RATE, 0, balls));
    }

    @Test
    void boundariesAndSixesAreCounted() {
        List<Ball> balls = List.of(hit(1, "A", 4), hit(2, "A", 6), hit(3, "A", 6), hit(4, "A", 1));
        assertEquals("So far: 1 four and 2 sixes (3 boundaries).", AnswerWriter.write(Intent.BOUNDARIES_COUNT, 0, balls));
        assertEquals("So far there have been 2 sixes.", AnswerWriter.write(Intent.SIXES_COUNT, 0, balls));
    }

    @Test
    void lastBallsShowShortCodesOldestFirst() {
        List<Ball> balls = List.of(
                hit(1, "A", 1), hit(2, "A", 0), hit(3, "A", 4),
                ball(4, 1, 0, "A", "Starc", 0, "none", 0, true, true, "bowled"),
                ball(5, 1, 0, "A", "Starc", 0, "wide", 1, false, false, null));
        assertEquals("Last 5 balls (oldest first): 1, 0, 4, W, Wd.", AnswerWriter.write(Intent.LAST_N_BALLS, 6, balls));
        assertEquals("Last 2 balls (oldest first): W, Wd.", AnswerWriter.write(Intent.LAST_N_BALLS, 2, balls));
    }

    @Test
    void overSummaryDefaultsToTheLatestOver() {
        List<Ball> balls = List.of(
                hit(1, "A", 6),
                ball(2, 1, 3, "A", "Starc", 1, "none", 0, true, false, null),
                ball(3, 1, 3, "A", "Starc", 0, "none", 0, true, true, "bowled"),
                ball(4, 1, 3, "A", "Starc", 0, "wide", 1, false, false, null));
        assertEquals("Over 4 of innings 1: 2 runs and 1 wicket from 2 legal balls.",
                AnswerWriter.write(Intent.OVER_SUMMARY, 0, balls));
        assertEquals("There are no balls for over 9 in innings 1 yet.", AnswerWriter.write(Intent.OVER_SUMMARY, 9, balls));
    }

    @Test
    void unsupportedIsRefusedAndAnEmptyMatchHasNoAnswer() {
        assertEquals(AnswerWriter.REFUSAL, AnswerWriter.write(Intent.UNSUPPORTED, 0, List.of(hit(1, "A", 1))));
        assertEquals(AnswerWriter.NO_BALLS, AnswerWriter.write(Intent.TOP_SCORER, 0, List.of()));
    }
}