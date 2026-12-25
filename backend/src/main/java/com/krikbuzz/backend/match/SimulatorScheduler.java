package com.krikbuzz.backend.match;

import com.krikbuzz.backend.prediction.ScoringService;
import com.krikbuzz.backend.ws.MatchHub;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "app.simulator.enabled", havingValue = "true")
public class SimulatorScheduler {

    private static final Logger log = LoggerFactory.getLogger(SimulatorScheduler.class);
    private static final String MATCH_ID = "demo";

    private final SimulatorService simulator;
    private final SimulatorLock lock;
    private final MatchHub hub;
    private final MatchRepository matches;          // NEW: to read the current cycle
    private final ScoringService scoring;           // NEW: scores finished overs

    public SimulatorScheduler(SimulatorService simulator, SimulatorLock lock, MatchHub hub,
                              MatchRepository matches, ScoringService scoring) {
        this.simulator = simulator;
        this.lock = lock;
        this.hub = hub;
        this.matches = matches;
        this.scoring = scoring;
    }

    @Scheduled(initialDelay = 5000, fixedDelayString = "${app.simulator.delay-ms:2500}")
    public void tick() {
        try {
            if (!lock.tryAcquire()) {
                return;
            }
            simulator.playNextBall(MATCH_ID, System.currentTimeMillis())
                    .ifPresent(b -> {
                        log.info("ball seq={} innings={} over={}.{} runs={} extra={}{} wicket={}",
                                b.seq(), b.innings(), b.over(), b.ballInOver(),
                                b.runs(), b.extras(), b.extraType().equals("none") ? "" : " " + b.extraType(),
                                b.wicket());
                        hub.broadcast(b);                   // push to fans after it is saved
                        scoreFinishedOvers();               // NEW
                    });
        } catch (Exception e) {
            log.error("Simulator tick failed", e);
        }
    }

    /** After every ball: score overs that have finished, and tell the fans if anything changed. */
    private void scoreFinishedOvers() {
        try {
            int cycle = matches.findById(MATCH_ID).map(MatchRepository.MatchInfo::currentCycle).orElse(1);
            int scored = 0;
            for (int c = Math.max(1, cycle - 1); c <= cycle; c++) {    // the cycle may have just rolled over
                scored += scoring.scoreFinishedOvers(MATCH_ID, c);
            }
            if (scored > 0) {
                hub.broadcastEvent(MATCH_ID, "leaderboard", Map.of());
            }
        } catch (Exception e) {
            log.error("Scoring failed, it will be retried after the next ball", e);
        }
    }
}