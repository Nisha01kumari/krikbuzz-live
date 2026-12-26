package com.krikbuzz.backend.match;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.krikbuzz.backend.match.MatchRepository.MatchInfo;

@RestController
@RequestMapping("/api/matches")
public class MatchController {

    /** Cap per request: a very old cursor is served in chunks (client asks again with the last seq). */
    static final int MAX_BALLS_PER_REQUEST = 1000;

    /** JSON shape of one match (our own decision: the contract does not define it). */
    public record MatchView(String id, String teamA, String teamB, String status,
                            int oversLimit, int currentCycle, Scoreboard scoreboard) {}

    /**
     * One ball as returned by GET /balls: every field of Ball plus the AI commentary line.
     * commentary is null while the line is not ready yet (it is written after the ball is broadcast).
     */
    public record BallView(String matchId, long seq, int innings, int over, int ballInOver,
                           String batter, String bowler, int runs, String extraType, int extras,
                           boolean isLegal, boolean wicket, String wicketType, long ts,
                           String commentary) {

        static BallView from(Ball b, String commentary) {
            return new BallView(b.matchId(), b.seq(), b.innings(), b.over(), b.ballInOver(),
                    b.batter(), b.bowler(), b.runs(), b.extraType(), b.extras(),
                    b.isLegal(), b.wicket(), b.wicketType(), b.ts(), commentary);
        }
    }

    private final MatchRepository matches;
    private final BallRepository balls;
    private final ScoreboardService scoreboards;
    private final SimulatorService simulator;

    public MatchController(MatchRepository matches, BallRepository balls,
                           ScoreboardService scoreboards, SimulatorService simulator) {
        this.matches = matches;
        this.balls = balls;
        this.scoreboards = scoreboards;
        this.simulator = simulator;
    }

    @GetMapping
    public List<MatchView> list() {
        return matches.findAll().stream().map(this::view).toList();
    }

    @GetMapping("/{id}")
    public MatchView detail(@PathVariable String id) {
        return view(find(id));
    }

    /** Catch-up API: every ball with seq > since, oldest first, with its commentary if it exists. */
    @GetMapping("/{id}/balls")
    public Map<String, Object> balls(@PathVariable String id,
                                     @RequestParam(defaultValue = "0") String since) {
        long sinceSeq = parseSince(since);
        find(id);   // unknown match -> 404
        List<Ball> found = balls.findSince(id, sinceSeq, MAX_BALLS_PER_REQUEST);
        Map<Long, String> lines = balls.findCommentarySince(id, sinceSeq, MAX_BALLS_PER_REQUEST);
        List<BallView> out = found.stream()
                .map(b -> BallView.from(b, lines.get(b.seq())))
                .toList();
        return Map.of("balls", out);
    }

    /** Admin only (SecurityConfig): plays ONE extra simulated ball for this match. */
    @PostMapping("/{id}/simulate")
    public Map<String, Object> simulate(@PathVariable String id) {
        find(id);
        Optional<Ball> ball = simulator.playNextBall(id, System.currentTimeMillis());
        return ball.<Map<String, Object>>map(b -> Map.of("played", true, "ball", b))
                .orElse(Map.of("played", false));
    }

    private MatchInfo find(String id) {
        return matches.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));
    }

    private MatchView view(MatchInfo m) {
        List<Ball> played = balls.findByCycle(m.id(), m.currentCycle());
        Scoreboard sb = scoreboards.computeScoreboard(played, m.oversLimit());
        return new MatchView(m.id(), m.teamA(), m.teamB(), m.status(),
                m.oversLimit(), m.currentCycle(), sb);
    }

    private static long parseSince(String raw) {
        try {
            long value = Long.parseLong(raw);
            if (value >= 0) {
                return value;
            }
        } catch (NumberFormatException ignored) {
            // falls through to the 400 below
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "since must be a non-negative integer");
    }
}