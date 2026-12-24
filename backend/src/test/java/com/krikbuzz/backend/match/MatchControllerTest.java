package com.krikbuzz.backend.match;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.krikbuzz.backend.auth.JwtService;
import com.krikbuzz.backend.config.SecurityConfig;
import com.krikbuzz.backend.match.MatchRepository.MatchInfo;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.List;
import java.util.Map;

@WebMvcTest(value = MatchController.class,
        properties = "app.jwt.secret=test-secret-that-is-at-least-32-characters-long")
@Import({SecurityConfig.class, JwtService.class})
class MatchControllerTest {

    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @MockitoBean MatchRepository matches;
    @MockitoBean SimulatorService simulator;
    @MockitoBean BallRepository balls;
    @MockitoBean ScoreboardService scoreboards;

    private String bearer(String role) {
        return "Bearer " + jwt.issue(1L, role);
    }

    private static MatchInfo demoMatch() {
        return new MatchInfo("demo", "India", "Australia", "live", 1, 20);
    }

    @Test
    void noTokenGives401() throws Exception {
        mvc.perform(post("/api/matches/demo/simulate"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void fanTokenGives403() throws Exception {
        mvc.perform(post("/api/matches/demo/simulate")
                        .header("Authorization", bearer("fan")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminWithUnknownMatchGives404() throws Exception {
        when(matches.findById("nope")).thenReturn(Optional.empty());

        mvc.perform(post("/api/matches/nope/simulate")
                        .header("Authorization", bearer("admin")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Match not found"));
    }

    @Test
    void adminPlaysOneBall() throws Exception {
        when(matches.findById("demo")).thenReturn(Optional.of(demoMatch()));
        Ball ball = new Ball("demo", 5, 1, 0, 4, "Aarav", "Mason",
                1, "none", 0, true, false, null, 1000L);
        when(simulator.playNextBall(eq("demo"), anyLong())).thenReturn(Optional.of(ball));

        mvc.perform(post("/api/matches/demo/simulate")
                        .header("Authorization", bearer("admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.played").value(true))
                .andExpect(jsonPath("$.ball.seq").value(5))
                .andExpect(jsonPath("$.ball.runs").value(1));
    }

    @Test
    void adminGetsPlayedFalseWhenSimulatorSkips() throws Exception {
        when(matches.findById("demo")).thenReturn(Optional.of(demoMatch()));
        when(simulator.playNextBall(eq("demo"), anyLong())).thenReturn(Optional.empty());

        mvc.perform(post("/api/matches/demo/simulate")
                        .header("Authorization", bearer("admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.played").value(false));
    }

        // ---------- GET endpoints (any logged-in user) ----------

    private static Ball ball(long seq) {
        return new Ball("demo", seq, 1, 0, 0, "Aarav", "Mason",
                1, "none", 0, true, false, null, 1000L);
    }

    private static Scoreboard sampleScoreboard() {
        return new Scoreboard(1, 10, 1, 12, "2.0", 5.0, 2,
                List.of(), Map.of(), Map.of(), false);
    }

    @Test
    void listNeedsAToken() throws Exception {
        mvc.perform(get("/api/matches"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void listReturnsMatchesWithScoreboard() throws Exception {
        when(matches.findAll()).thenReturn(List.of(demoMatch()));
        when(balls.findByCycle("demo", 1)).thenReturn(List.of());
        when(scoreboards.computeScoreboard(anyList(), eq(20))).thenReturn(sampleScoreboard());

        mvc.perform(get("/api/matches").header("Authorization", bearer("fan")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("demo"))
                .andExpect(jsonPath("$[0].teamA").value("India"))
                .andExpect(jsonPath("$[0].scoreboard.runs").value(10))
                .andExpect(jsonPath("$[0].scoreboard.overs").value("2.0"));
    }

    @Test
    void detailReturnsFullScoreboard() throws Exception {
        when(matches.findById("demo")).thenReturn(Optional.of(demoMatch()));
        when(balls.findByCycle("demo", 1)).thenReturn(List.of());
        when(scoreboards.computeScoreboard(anyList(), eq(20))).thenReturn(sampleScoreboard());

        mvc.perform(get("/api/matches/demo").header("Authorization", bearer("fan")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("demo"))
                .andExpect(jsonPath("$.scoreboard.wickets").value(1))
                .andExpect(jsonPath("$.scoreboard.legalBalls").value(12));
    }

    @Test
    void detailOfUnknownMatchGives404() throws Exception {
        when(matches.findById("nope")).thenReturn(Optional.empty());

        mvc.perform(get("/api/matches/nope").header("Authorization", bearer("fan")))
                .andExpect(status().isNotFound());
    }

    @Test
    void ballsAfterSinceComeInOrder() throws Exception {
        when(matches.findById("demo")).thenReturn(Optional.of(demoMatch()));
        when(balls.findSince("demo", 10L, MatchController.MAX_BALLS_PER_REQUEST))
                .thenReturn(List.of(ball(11), ball(12)));

        mvc.perform(get("/api/matches/demo/balls?since=10").header("Authorization", bearer("fan")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balls.length()").value(2))
                .andExpect(jsonPath("$.balls[0].seq").value(11))
                .andExpect(jsonPath("$.balls[1].seq").value(12));
    }

    @Test
    void sinceDefaultsToZero() throws Exception {
        when(matches.findById("demo")).thenReturn(Optional.of(demoMatch()));
        when(balls.findSince("demo", 0L, MatchController.MAX_BALLS_PER_REQUEST))
                .thenReturn(List.of(ball(1)));

        mvc.perform(get("/api/matches/demo/balls").header("Authorization", bearer("fan")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balls[0].seq").value(1));

        verify(balls).findSince("demo", 0L, MatchController.MAX_BALLS_PER_REQUEST);
    }

    @Test
    void invalidSinceGives400() throws Exception {
        when(matches.findById("demo")).thenReturn(Optional.of(demoMatch()));

        mvc.perform(get("/api/matches/demo/balls?since=abc").header("Authorization", bearer("fan")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("since must be a non-negative integer"));

        mvc.perform(get("/api/matches/demo/balls?since=-5").header("Authorization", bearer("fan")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void ballsOfUnknownMatchGives404() throws Exception {
        when(matches.findById("nope")).thenReturn(Optional.empty());

        mvc.perform(get("/api/matches/nope/balls?since=0").header("Authorization", bearer("fan")))
                .andExpect(status().isNotFound());
    }



   
}