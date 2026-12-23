package com.krikbuzz.backend.match;

import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import com.krikbuzz.backend.match.BallGenerator.Outcome;
import com.krikbuzz.backend.match.MatchRepository.MatchInfo;

@Service
public class SimulatorService {

    private static final Logger log = LoggerFactory.getLogger(SimulatorService.class);

    static final long PAUSE_AFTER_MATCH_MS = 10_000;

    // Made-up player names (no real people)
    private static final String[] TEAM_A = {
        "Aarav", "Vihaan", "Reyansh", "Kabir", "Ishaan", "Arjun",
        "Dhruv", "Rohan", "Karan", "Neel", "Veer"};
    private static final String[] TEAM_B = {
        "Liam", "Noah", "Oliver", "Jack", "Henry", "Leo",
        "Mason", "Ethan", "Logan", "Owen", "Caleb"};

    private final MatchRepository matches;
    private final BallRepository balls;
    private final ScoreboardService scoreboards;
    private final BallGenerator generator;

    public SimulatorService(MatchRepository matches, BallRepository balls,
                            ScoreboardService scoreboards, BallGenerator generator) {
        this.matches = matches;
        this.balls = balls;
        this.scoreboards = scoreboards;
        this.generator = generator;
    }

    /** Plays one ball. Returns empty when it waited or skipped (nothing was saved). */
    public Optional<Ball> playNextBall(String matchId, long nowMillis) {
        MatchInfo match = matches.findById(matchId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown match: " + matchId));

        int cycle = match.currentCycle();
        List<Ball> played = balls.findByCycle(matchId, cycle);
        Scoreboard sb = scoreboards.computeScoreboard(played, match.oversLimit());

        int innings = sb.innings();
        int legalBalls = sb.legalBalls();
        int wickets = sb.wickets();

        if (sb.isInningsOver()) {
            if (innings == 1) {
                innings = 2;            // second innings starts fresh
                legalBalls = 0;
                wickets = 0;
            } else {
                long lastTs = played.get(played.size() - 1).ts();
                if (nowMillis - lastTs < PAUSE_AFTER_MATCH_MS) {
                    return Optional.empty();   // still in the 10 s pause
                }
                cycle = cycle + 1;             // new replay of the demo match
                matches.updateCycle(matchId, cycle);
                innings = 1;
                legalBalls = 0;
                wickets = 0;
            }
        }

        boolean firstInnings = innings == 1;
        String[] batting = firstInnings ? TEAM_A : TEAM_B;
        String[] bowling = firstInnings ? TEAM_B : TEAM_A;

        int over = legalBalls / 6;
        String batter = batting[Math.min(wickets, batting.length - 1)];
        String bowler = bowling[6 + (over % 5)];

        Outcome o = generator.next();
        long seq = balls.nextSeq(matchId);
        Ball ball = new Ball(matchId, seq, innings, over, legalBalls % 6, batter, bowler,
                o.runs(), o.extraType(), o.extras(), o.isLegal(),
                o.wicket(), o.wicketType(), nowMillis);

        try {
            balls.insert(ball, cycle);
        } catch (DuplicateKeyException e) {
            log.warn("seq {} already taken for match {}, skipping this tick", seq, matchId);
            return Optional.empty();
        }
        return Optional.of(ball);
    }
}