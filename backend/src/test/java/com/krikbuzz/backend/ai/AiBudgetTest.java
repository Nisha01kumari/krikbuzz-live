package com.krikbuzz.backend.ai;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AiBudgetTest {

    @Test
    void allowsUpToThePerMinuteLimitThenRefuses() {
        AiBudget budget = new AiBudget(2, 100);
        assertTrue(budget.tryAcquire(1_000));
        assertTrue(budget.tryAcquire(2_000));
        assertFalse(budget.tryAcquire(3_000));
    }

    @Test
    void theMinuteWindowSlides() {
        AiBudget budget = new AiBudget(1, 100);
        assertTrue(budget.tryAcquire(0));
        assertFalse(budget.tryAcquire(59_999));
        assertTrue(budget.tryAcquire(60_001));
    }

    @Test
    void theDailyLimitStopsEvenWhenTheMinuteIsFree() {
        AiBudget budget = new AiBudget(100, 2);
        assertTrue(budget.tryAcquire(0));
        assertTrue(budget.tryAcquire(120_000));
        assertFalse(budget.tryAcquire(240_000));
        assertTrue(budget.tryAcquire(86_400_001L));       // the first call left the 24 h window
    }
}