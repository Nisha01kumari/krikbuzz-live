package com.krikbuzz.backend.match;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

import com.krikbuzz.backend.match.BallGenerator.Outcome;
import com.krikbuzz.backend.match.MatchRepository.MatchInfo;
import static org.mockito.ArgumentMatchers.anyString;

class SimulatorServiceTest {

    private final MatchRepository matches = mock(MatchRepository.class);
    private final BallRepository balls = mock(BallRepository.class);
    private final BallGenerator generator = mock(BallGenerator.class);
    private final SimulatorService sim =
            new SimulatorService(matches, balls, new ScoreboardService(), generator);

    @BeforeEach
    void setUp() {
        // Every generated ball is "1 run, legal, no wicket"
        when(generator.next()).thenReturn(new Outcome(1, "none", 0, true, false, null));
    }

    // ---- helpers ----

    private void matchWith(int cycle, int oversLimit, List<Ball> played, long nextSeq) {
        when(matches.findById("demo")).thenReturn(Optional.of(
                new MatchInfo("demo", "India", "Australia", "live", cycle, oversLimit)));
        when(balls.findByCycle("demo", cycle)).thenReturn(played);
        when(balls.nextSeq("demo")).thenReturn(nextSeq);
    }

    private static List<Ball> legalBalls(int innings, long startSeq, int count, long ts) {
        List<Ball> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(new Ball("demo", startSeq + i, innings, i / 6, i % 6, "b", "w",
                    0, "none", 0, true, false, null, ts));
        }
        return list;
    }

    private static List<Ball> concat(List<Ball> a, List<Ball> b) {
        List<Ball> all = new ArrayList<>(a);
        all.addAll(b);
        return all;
    }

    // ---- tests ----

    @Test
    void firstBallOfAFreshMatch() {
        matchWith(1, 1, List.of(), 1);

        Ball b = sim.playNextBall("demo", 5_000).orElseThrow();

        assertEquals(1, b.seq());
        assertEquals(1, b.innings());
        assertEquals(0, b.over());
        assertEquals(0, b.ballInOver());
        assertEquals(5_000, b.ts());
        verify(balls).insert(b, 1);
    }

    @Test
    void continuesTheSameInningsMidOver() {
        matchWith(1, 1, legalBalls(1, 1, 3, 1_000), 4);

        Ball b = sim.playNextBall("demo", 5_000).orElseThrow();

        assertEquals(4, b.seq());
        assertEquals(1, b.innings());
        assertEquals(0, b.over());
        assertEquals(3, b.ballInOver());
    }

    @Test
    void overNumberAdvancesAfterSixLegalBalls() {
        matchWith(1, 20, legalBalls(1, 1, 6, 1_000), 7);

        Ball b = sim.playNextBall("demo", 5_000).orElseThrow();

        assertEquals(1, b.innings());
        assertEquals(1, b.over());
        assertEquals(0, b.ballInOver());
    }

    @Test
    void startsSecondInningsWhenFirstIsOver() {
        matchWith(1, 1, legalBalls(1, 1, 6, 1_000), 7);

        Ball b = sim.playNextBall("demo", 5_000).orElseThrow();

        assertEquals(2, b.innings());
        assertEquals(0, b.over());
        assertEquals(0, b.ballInOver());
        assertEquals("Liam", b.batter());       // first batter of team B
        verify(matches, never()).updateCycle(anyString(), anyInt());
    }

    @Test
    void waitsDuringThePauseAfterTheMatch() {
        List<Ball> all = concat(legalBalls(1, 1, 6, 90_000), legalBalls(2, 7, 6, 100_000));
        matchWith(1, 1, all, 13);

        // 1 ms before the pause ends: the last ball was at 100_000
        long stillPausing = 100_000 + SimulatorService.PAUSE_AFTER_MATCH_MS - 1;
        Optional<Ball> result = sim.playNextBall("demo", stillPausing);

        assertTrue(result.isEmpty());
        verify(balls, never()).insert(any(Ball.class), anyInt());
        verify(matches, never()).updateCycle(anyString(), anyInt());
    }

    @Test
    void startsANewCycleAfterThePause() {
        List<Ball> all = concat(legalBalls(1, 1, 6, 90_000), legalBalls(2, 7, 6, 100_000));
        matchWith(1, 1, all, 13);

               // the pause is over: 1 ms after the last ball plus the pause
        Ball b = sim.playNextBall("demo", 100_000 + SimulatorService.PAUSE_AFTER_MATCH_MS + 1).orElseThrow(); // 11 s later

        assertEquals(13, b.seq());               // seq keeps growing, never resets
        assertEquals(1, b.innings());
        assertEquals(0, b.over());
        verify(matches).updateCycle("demo", 2);
        verify(balls).insert(b, 2);
    }

    @Test
    void duplicateSeqIsSkippedNotCrashed() {
        matchWith(1, 1, List.of(), 1);
        doThrow(new DuplicateKeyException("dup"))
                .when(balls).insert(any(Ball.class), anyInt());

        assertTrue(sim.playNextBall("demo", 5_000).isEmpty());
    }

    @Test
    void unknownMatchThrows() {
        when(matches.findById("nope")).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> sim.playNextBall("nope", 1_000));
    }
}