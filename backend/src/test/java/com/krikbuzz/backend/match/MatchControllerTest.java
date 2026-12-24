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

@WebMvcTest(value = MatchController.class,
        properties = "app.jwt.secret=test-secret-that-is-at-least-32-characters-long")
@Import({SecurityConfig.class, JwtService.class})
class MatchControllerTest {

    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @MockitoBean MatchRepository matches;
    @MockitoBean SimulatorService simulator;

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
}