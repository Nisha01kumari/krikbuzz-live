package com.krikbuzz.backend.match;

import com.krikbuzz.backend.ws.MatchHub;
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
    private final MatchHub hub;                             // CHANGE 1: the shared hub

    public SimulatorScheduler(SimulatorService simulator, SimulatorLock lock, MatchHub hub) {   // CHANGE 2
        this.simulator = simulator;
        this.lock = lock;
        this.hub = hub;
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
                        hub.broadcast(b);                   // CHANGE 3: push to fans after it is saved
                    });
        } catch (Exception e) {
            log.error("Simulator tick failed", e);
        }
    }
}