package com.krikbuzz.backend.match;

import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/matches")
public class MatchController {

    private final MatchRepository matches;
    private final SimulatorService simulator;

    public MatchController(MatchRepository matches, SimulatorService simulator) {
        this.matches = matches;
        this.simulator = simulator;
    }

    /** Admin only (SecurityConfig): plays ONE extra simulated ball for this match. */
    @PostMapping("/{id}/simulate")
    public Map<String, Object> simulate(@PathVariable String id) {
        if (matches.findById(id).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found");
        }
        Optional<Ball> ball = simulator.playNextBall(id, System.currentTimeMillis());
        return ball.<Map<String, Object>>map(b -> Map.of("played", true, "ball", b))
                .orElse(Map.of("played", false));
    }
}