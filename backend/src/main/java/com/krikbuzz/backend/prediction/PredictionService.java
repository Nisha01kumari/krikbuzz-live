package com.krikbuzz.backend.prediction;

import com.krikbuzz.backend.match.BallRepository;
import com.krikbuzz.backend.match.MatchRepository;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.util.ArrayList;
import java.util.List;

@Service
public class PredictionService {

    /** The three allowed guesses for the runs in one over. */
    static final Set<String> BUCKETS = Set.of("0-5", "6-10", "11+");

    private final MatchRepository matches;
    private final BallRepository balls;
    private final PredictionRepository predictions;

    public PredictionService(MatchRepository matches, BallRepository balls, PredictionRepository predictions) {
        this.matches = matches;
        this.balls = balls;
        this.predictions = predictions;
    }

    /**
     * Saves one prediction, or throws ResponseStatusException:
     * 400 bad input, 404 unknown match, 409 locked or already predicted.
     */
    public void predict(String matchId, long userId, int innings, int over, String bucket) {
        // 1. The database does not enforce CHECK on TiDB, so the bucket is checked here.
        if (bucket == null || !BUCKETS.contains(bucket)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid_bucket");
        }
        // 2. The match must exist. We also need its current cycle and number of overs.
        MatchRepository.MatchInfo match = matches.findById(matchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "match_not_found"));
        // 3. innings is 1 or 2, over is 0-based: 0 .. oversLimit - 1.
        if (innings < 1 || innings > 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid_innings");
        }
        if (over < 0 || over >= match.oversLimit()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid_over");
        }
        // 4. Lock: the first legal ball of this over already exists.
        if (balls.hasLegalBall(matchId, match.currentCycle(), innings, over)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "prediction_locked");
        }
        // 5. Insert. The UNIQUE constraint decides if two requests arrive together.
        try {
            predictions.insert(matchId, match.currentCycle(), userId, innings, over, bucket);
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "already_predicted");
        }
    }
    
    /** One leaderboard line, with the rank. */
    public record LeaderboardEntry(int rank, long userId, String name, long points) {
    }

    /** Best fans first. Equal points share a rank (1, 1, 3). The limit is kept between 1 and 100. */
    public List<LeaderboardEntry> leaderboard(String matchId, int limit) {
        if (matches.findById(matchId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "match_not_found");
        }
        int capped = Math.max(1, Math.min(limit, 100));
        List<PredictionRepository.ScoreRow> rows = predictions.leaderboard(matchId, capped);
        List<LeaderboardEntry> result = new ArrayList<>();
        int rank = 0;
        long previousPoints = -1;
        for (int i = 0; i < rows.size(); i++) {
            PredictionRepository.ScoreRow row = rows.get(i);
            if (row.points() != previousPoints) {
                rank = i + 1;                       // a new score starts a new rank
                previousPoints = row.points();
            }
            result.add(new LeaderboardEntry(rank, row.userId(), row.name(), row.points()));
        }
        return result;
    }
}