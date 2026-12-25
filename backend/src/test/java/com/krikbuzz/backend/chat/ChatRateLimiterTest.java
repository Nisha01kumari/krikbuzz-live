package com.krikbuzz.backend.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ChatRateLimiterTest {

    private final ChatRateLimiter limiter = new ChatRateLimiter();

    private void sendFiveMessagesBeforeOneSecond(long userId) {
        for (long t : new long[] {0, 200, 400, 600, 800}) {
            assertEquals(0, limiter.tryAcquire(userId, t));
        }
    }

    @Test
    void sixthMessageInsideTheWindowIsRejectedWithTheWaitTime() {
        sendFiveMessagesBeforeOneSecond(1);
        // second 5: the first message (second 0) is still 5 seconds away from leaving the window
        assertEquals(5, limiter.tryAcquire(1, 5_000));
    }

    @Test
    void fanCanSendAgainWhenTheOldestMessageLeavesTheWindow() {
        sendFiveMessagesBeforeOneSecond(1);
        assertEquals(0, limiter.tryAcquire(1, 10_000));
    }

    @Test
    void waitTimeIsRoundedUpToWholeSeconds() {
        sendFiveMessagesBeforeOneSecond(1);
        // 9.5 s: only 0.5 s left until the oldest leaves, so the answer is 1, not 0
        assertEquals(1, limiter.tryAcquire(1, 9_500));
    }

    @Test
    void eachFanHasHisOwnLimit() {
        sendFiveMessagesBeforeOneSecond(1);
        assertEquals(0, limiter.tryAcquire(2, 900));
    }
}