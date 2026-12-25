package com.krikbuzz.backend.prediction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.krikbuzz.backend.match.BallRepository;
import java.util.List;
import org.junit.jupiter.api.Test;

class ScoringServiceTest {

    private final BallRepository balls = mock(BallRepository.class);
    private final PredictionRepository predictions = mock(PredictionRepository.class);
    private final ScoringService service = new ScoringService(balls, predictions);

    @Test
    void scoresAFinishedOverByItsTotalRuns() {
        when(predictions.findFinishedUnscoredOvers("demo", 1))
                .thenReturn(List.of(new PredictionRepository.FinishedOver(1, 4)));
        when(balls.overRuns("demo", 1, 1, 4)).thenReturn(11);      // 11 runs -> bucket 11+

        int scored = service.scoreFinishedOvers("demo", 1);

        assertEquals(1, scored);
        verify(predictions).markScored("demo", 1, 1, 4, "0-5", 0);
        verify(predictions).markScored("demo", 1, 1, 4, "6-10", 3);
        verify(predictions).markScored("demo", 1, 1, 4, "11+", 10);
    }

    @Test
    void doesNothingWhenNoOverIsFinished() {
        when(predictions.findFinishedUnscoredOvers("demo", 1)).thenReturn(List.of());

        assertEquals(0, service.scoreFinishedOvers("demo", 1));

        verify(predictions, never()).markScored(anyString(), anyInt(), anyInt(), anyInt(), anyString(), anyInt());
        verifyNoInteractions(balls);
    }
}