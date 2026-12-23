package com.krikbuzz.backend.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ScoreboardServiceTest {

    private static final int T20 = 20;
    private final ScoreboardService service = new ScoreboardService();
    private long seq = 0;

    // ---------- helpers: each one builds a single delivery with a growing seq ----------
    private Ball ball(int innings, int over, String batter, String bowler, int runs,
                      String extraType, int extras, boolean legal, boolean wicket, String wicketType) {
        seq++;
        return new Ball("demo", seq, innings, over, 0, batter, bowler, runs, extraType, extras,
                legal, wicket, wicketType, 0L);
    }

    private Ball run(int runs) {
        return ball(1, 0, "Kohli", "Starc", runs, "none", 0, true, false, null);
    }

    private Ball runInOver(int over, int runs) {
        return ball(1, over, "Kohli", "Starc", runs, "none", 0, true, false, null);
    }

    private Ball wide() {
        return ball(1, 0, "Kohli", "Starc", 0, "wide", 1, false, false, null);
    }

    private Ball noBall(int batRuns) {
        return ball(1, 0, "Kohli", "Starc", batRuns, "noball", 1, false, false, null);
    }

    private Ball bye(int byes) {
        return ball(1, 0, "Kohli", "Starc", 0, "bye", byes, true, false, null);
    }

    private Ball wicket(String type) {
        return ball(1, 0, "Kohli", "Starc", 0, "none", 0, true, true, type);
    }

    /** "count" legal balls spread over overs of 6, each scoring runsEach. */
    private List<Ball> legalBalls(int count, int runsEach) {
        List<Ball> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(runInOver(i / 6, runsEach));
        }
        return list;
    }

    // ---------- tests ----------

    @Test
    void noBallsYetGivesAnEmptyScoreboard() {
        Scoreboard sb = service.computeScoreboard(List.of(), T20);
        assertEquals(0, sb.runs());
        assertEquals("0.0", sb.overs());
        assertEquals(0.0, sb.runRate());
        assertFalse(sb.isInningsOver());
    }

    @Test
    void firstBallIsADotBallWithNoDivideByZero() {
        Scoreboard sb = service.computeScoreboard(List.of(run(0)), T20);
        assertEquals(1, sb.legalBalls());
        assertEquals("0.1", sb.overs());
        assertEquals(0.0, sb.runRate());
    }

    @Test
    void firstBallBoundaryGivesRunRateOf24() {
        // 4 runs from 1 ball = 4 / (1/6) = 24.0 runs per over.
        Scoreboard sb = service.computeScoreboard(List.of(run(4)), T20);
        assertEquals(24.0, sb.runRate(), 0.001);
    }

    @Test
    void aWideAddsARunButIsNotALegalBall() {
        Scoreboard sb = service.computeScoreboard(List.of(wide()), T20);
        assertEquals(1, sb.runs());
        assertEquals(1, sb.extras());
        assertEquals(0, sb.legalBalls());
        assertEquals("0.0", sb.overs());
    }

    @Test
    void twoWidesAndANoBallGiveThreeRunsButNoLegalBalls() {
        Scoreboard sb = service.computeScoreboard(List.of(wide(), wide(), noBall(0)), T20);
        assertEquals(3, sb.runs());
        assertEquals(3, sb.extras());
        assertEquals(0, sb.legalBalls());
        assertEquals("0.0", sb.overs());
        assertEquals(0.0, sb.runRate()); // no legal ball yet, so no divide by zero
    }

    @Test
    void noBallWithASixIsSevenRunsAndTheBatterGetsSix() {
        Scoreboard sb = service.computeScoreboard(List.of(noBall(6)), T20);
        assertEquals(7, sb.runs());
        assertEquals(1, sb.extras());
        assertEquals(0, sb.legalBalls());
        assertEquals(new Scoreboard.BatterStats(6, 1, 0, 1), sb.batters().get("Kohli"));
        assertEquals(7, sb.bowlers().get("Starc").runsConceded());
    }

    @Test
    void byesCountAsALegalBallButNotAsBatterRunsOrBowlerRuns() {
        Scoreboard sb = service.computeScoreboard(List.of(bye(2)), T20);
        assertEquals(2, sb.runs());
        assertEquals(2, sb.extras());
        assertEquals(1, sb.legalBalls());
        assertEquals(new Scoreboard.BatterStats(0, 1, 0, 0), sb.batters().get("Kohli"));
        assertEquals(0, sb.bowlers().get("Starc").runsConceded());
    }

    @Test
    void aWicketCountsForTheTeamAndTheBowler() {
        Scoreboard sb = service.computeScoreboard(List.of(wicket("bowled")), T20);
        assertEquals(1, sb.wickets());
        assertEquals(1, sb.bowlers().get("Starc").wickets());
    }

    @Test
    void aRunOutIsNotTheBowlersWicket() {
        Scoreboard sb = service.computeScoreboard(List.of(wicket("run out")), T20);
        assertEquals(1, sb.wickets());
        assertEquals(0, sb.bowlers().get("Starc").wickets());
    }

    @Test
    void anOverWithSevenDeliveriesIsStillOneOver() {
        // 6 legal balls + 1 wide, all in over 0.
        List<Ball> balls = new ArrayList<>(legalBalls(5, 1));
        balls.add(wide());
        balls.add(runInOver(0, 1));
        Scoreboard sb = service.computeScoreboard(balls, T20);
        assertEquals(6, sb.legalBalls());
        assertEquals("1.0", sb.overs());
        assertEquals(7, sb.runs()); // 6 runs off 6 legal balls + 1 wide
        assertEquals(7, sb.currentOver().size());
    }

    @Test
    void oversAreWrittenAsOversDotBalls() {
        // 27 legal balls = 4 complete overs and 3 balls.
        assertEquals("4.3", service.computeScoreboard(legalBalls(27, 0), T20).overs());
    }

    @Test
    void runRateUsesLegalBallsOnly() {
        // 12 legal balls of 1 run (= 12) + 3 wides (= 3) -> 15 runs in 2 overs = 7.5.
        List<Ball> balls = new ArrayList<>(legalBalls(12, 1));
        balls.add(wide());
        balls.add(wide());
        balls.add(wide());
        Scoreboard sb = service.computeScoreboard(balls, T20);
        assertEquals(15, sb.runs());
        assertEquals(7.5, sb.runRate(), 0.001);
    }

    @Test
    void tenWicketsEndTheInnings() {
        List<Ball> nine = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            nine.add(wicket("bowled"));
        }
        assertFalse(service.computeScoreboard(nine, T20).isInningsOver());
        nine.add(wicket("caught"));
        assertTrue(service.computeScoreboard(nine, T20).isInningsOver());
    }

    @Test
    void theLastLegalBallOfTheOversLimitEndsTheInnings() {
        // 119 legal balls: not over yet. The 120th ball (end of over 20) ends it.
        assertFalse(service.computeScoreboard(legalBalls(119, 0), T20).isInningsOver());
        assertTrue(service.computeScoreboard(legalBalls(120, 0), T20).isInningsOver());
    }

    @Test
    void aShorterOversLimitEndsTheInningsEarlier() {
        assertTrue(service.computeScoreboard(legalBalls(6, 0), 1).isInningsOver());
    }

    @Test
    void whenThereAreTwoInningsTheLatestOneIsReported() {
        List<Ball> balls = new ArrayList<>(legalBalls(3, 1)); // innings 1: 3 runs
        balls.add(ball(2, 0, "Smith", "Bumrah", 4, "none", 0, true, false, null));
        balls.add(ball(2, 0, "Smith", "Bumrah", 4, "none", 0, true, false, null));
        Scoreboard sb = service.computeScoreboard(balls, T20);
        assertEquals(2, sb.innings());
        assertEquals(8, sb.runs()); // only innings 2 counts
        assertEquals(2, sb.legalBalls());
    }

    @Test
    void currentOverShowsOnlyTheLatestOverEvenIfInputIsUnsorted() {
        Ball first = runInOver(0, 1);
        Ball second = runInOver(1, 2);
        Scoreboard sb = service.computeScoreboard(List.of(second, first), T20); // reversed order
        assertEquals(1, sb.currentOver().size());
        assertEquals(second, sb.currentOver().get(0));
        assertEquals(3, sb.runs());
    }

    @Test
    void batterStatsIgnoreWidesAndCountBoundaries() {
        Scoreboard sb = service.computeScoreboard(List.of(run(4), run(6), wide(), run(1)), T20);
        // 11 runs, 3 balls faced (a wide is not faced), one four, one six.
        assertEquals(new Scoreboard.BatterStats(11, 3, 1, 1), sb.batters().get("Kohli"));
    }

    @Test
    void bowlerIsChargedForWidesButNotForByes() {
        Scoreboard sb = service.computeScoreboard(List.of(wide(), bye(2), run(4)), T20);
        // wide 1 + bye 0 + four 4 = 5 conceded; legal balls: the bye and the four = 2.
        assertEquals(new Scoreboard.BowlerStats(2, "0.2", 5, 0), sb.bowlers().get("Starc"));
    }
}