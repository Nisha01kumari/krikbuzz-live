package com.krikbuzz.backend.match;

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

    public SimulatorScheduler(SimulatorService simulator) {
        this.simulator = simulator;
    }

    @Scheduled(initialDelay = 5000, fixedDelayString = "${app.simulator.delay-ms:2500}")
    public void tick() {
        try {
            simulator.playNextBall(MATCH_ID, System.currentTimeMillis())
                    .ifPresent(b -> log.info("ball seq={} innings={} over={}.{} runs={} extra={}{} wicket={}",
                            b.seq(), b.innings(), b.over(), b.ballInOver(),
                            b.runs(), b.extras(), b.extraType().equals("none") ? "" : " " + b.extraType(),
                            b.wicket()));
        } catch (Exception e) {
            log.error("Simulator tick failed", e);
        }
    }
}