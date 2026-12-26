package com.krikbuzz.backend.ask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AskRateLimiterTest {

    @Test
    void threeQuestionsAreAllowedThenTheFourthMustWait() {
        AskRateLimiter limiter = new AskRateLimiter();
        assertEquals(0, limiter.tryAcquire(1, 0));
        assertEquals(0, limiter.tryAcquire(1, 1_000));
        assertEquals(0, limiter.tryAcquire(1, 2_000));
        long wait = limiter.tryAcquire(1, 3_000);
        assertEquals(17, wait);                     // the first question leaves the window at 20 000 ms
    }

    @Test
    void theWindowSlidesAndOtherFansAreNotAffected() {
        AskRateLimiter limiter = new AskRateLimiter();
        limiter.tryAcquire(1, 0);
        limiter.tryAcquire(1, 0);
        limiter.tryAcquire(1, 0);
        assertTrue(limiter.tryAcquire(1, 5_000) > 0);
        assertEquals(0, limiter.tryAcquire(2, 5_000));          // another fan
        assertEquals(0, limiter.tryAcquire(1, 20_000));         // the old questions have left the window
    }
}