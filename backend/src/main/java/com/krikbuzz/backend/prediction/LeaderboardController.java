package com.krikbuzz.backend.prediction;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/matches/{matchId}/leaderboard")
public class LeaderboardController {

    private final PredictionService service;

    public LeaderboardController(PredictionService service) {
        this.service = service;
    }

    @GetMapping
    public List<PredictionService.LeaderboardEntry> get(
            @PathVariable String matchId,
            @RequestParam(defaultValue = "20") int limit) {
        return service.leaderboard(matchId, limit);
    }
}