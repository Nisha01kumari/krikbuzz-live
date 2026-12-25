package com.krikbuzz.backend.prediction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.krikbuzz.backend.match.BallRepository;
import com.krikbuzz.backend.match.MatchRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.server.ResponseStatusException;

class PredictionServiceTest {

    private final MatchRepository matches = mock(MatchRepository.class);
    private final BallRepository balls = mock(BallRepository.class);
    private final PredictionRepository predictions = mock(PredictionRepository.class);
    private final PredictionService service = new PredictionService(matches, balls, predictions);

    private void demoMatchExists() {
        when(matches.findById("demo")).thenReturn(Optional.of(
                new MatchRepository.MatchInfo("demo", "India", "Australia", "live", 1, 20)));
    }

    private void assertRejected(int status, String reason, Runnable call) {
        ResponseStatusException e = assertThrows(ResponseStatusException.class, call::run);
        assertEquals(status, e.getStatusCode().value());
        assertEquals(reason, e.getReason());
    }

    private void verifyNothingSaved() {
        verify(predictions, never()).insert(anyString(), anyInt(), anyLong(), anyInt(), anyInt(), anyString());
    }

    @Test
    void savesAValidPrediction() {
        demoMatchExists();
        service.predict("demo", 7L, 1, 3, "6-10");
        verify(predictions).insert("demo", 1, 7L, 1, 3, "6-10");
    }

    @Test
    void unknownBucketIsRejected() {
        assertRejected(400, "invalid_bucket", () -> service.predict("demo", 7L, 1, 3, "abc"));
        verifyNothingSaved();
    }

    @Test
    void unknownMatchIsRejected() {
        when(matches.findById("nope")).thenReturn(Optional.empty());
        assertRejected(404, "match_not_found", () -> service.predict("nope", 7L, 1, 3, "0-5"));
        verifyNothingSaved();
    }

    @Test
    void overOutsideTheMatchIsRejected() {
        demoMatchExists();
        assertRejected(400, "invalid_over", () -> service.predict("demo", 7L, 1, 20, "0-5"));
        assertRejected(400, "invalid_over", () -> service.predict("demo", 7L, 1, -1, "0-5"));
        assertRejected(400, "invalid_innings", () -> service.predict("demo", 7L, 3, 3, "0-5"));
        verifyNothingSaved();
    }

    @Test
    void lockedOverIsRejected() {
        demoMatchExists();
        when(balls.hasLegalBall("demo", 1, 1, 3)).thenReturn(true);
        assertRejected(409, "prediction_locked", () -> service.predict("demo", 7L, 1, 3, "0-5"));
        verifyNothingSaved();
    }

    @Test
    void secondPredictionForTheSameOverIsRejected() {
        demoMatchExists();
        doThrow(new DuplicateKeyException("dup"))
                .when(predictions).insert("demo", 1, 7L, 1, 3, "0-5");
        assertRejected(409, "already_predicted", () -> service.predict("demo", 7L, 1, 3, "0-5"));
    }

    @Test
    void equalPointsShareARank() {
        demoMatchExists();
        when(predictions.leaderboard("demo", 20)).thenReturn(List.of(
                new PredictionRepository.ScoreRow(1, "Asha", 30),
                new PredictionRepository.ScoreRow(2, "Bela", 30),
                new PredictionRepository.ScoreRow(3, "Chitra", 10)));

        List<PredictionService.LeaderboardEntry> board = service.leaderboard("demo", 20);

        assertEquals(List.of(1, 1, 3), board.stream().map(PredictionService.LeaderboardEntry::rank).toList());
    }

    @Test
    void leaderboardLimitIsKeptBetweenOneAndHundred() {
        demoMatchExists();
        when(predictions.leaderboard(anyString(), anyInt())).thenReturn(List.of());
        service.leaderboard("demo", 5000);
        verify(predictions).leaderboard("demo", 100);
        service.leaderboard("demo", 0);
        verify(predictions).leaderboard("demo", 1);
    }
}