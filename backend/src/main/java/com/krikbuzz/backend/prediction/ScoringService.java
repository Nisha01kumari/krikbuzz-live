package com.krikbuzz.backend.prediction;

import com.krikbuzz.backend.match.BallRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScoringService {

    private static final Logger log = LoggerFactory.getLogger(ScoringService.class);

    private final BallRepository balls;
    private final PredictionRepository predictions;

    public ScoringService(BallRepository balls, PredictionRepository predictions) {
        this.balls = balls;
        this.predictions = predictions;
    }

    /**
     * Scores every finished over that still has unscored predictions.
     * Returns how many overs were scored. Safe to call after every ball:
     * the scored = FALSE flag makes sure nothing is scored twice.
     */
    @Transactional
    public int scoreFinishedOvers(String matchId, int cycle) {
        List<PredictionRepository.FinishedOver> finished =
                predictions.findFinishedUnscoredOvers(matchId, cycle);
        for (PredictionRepository.FinishedOver o : finished) {
            int total = balls.overRuns(matchId, cycle, o.innings(), o.over());
            String actual = ScoringRules.bucketOf(total);
            for (String bucket : PredictionService.BUCKETS) {
                predictions.markScored(matchId, cycle, o.innings(), o.over(), bucket,
                        ScoringRules.points(bucket, actual));
            }
            log.info("scored over innings={} over={} runs={} bucket={}", o.innings(), o.over(), total, actual);
        }
        return finished.size();
    }
}