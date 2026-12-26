package com.krikbuzz.backend.ai;

import java.util.ArrayDeque;
import java.util.Deque;

/** Counts AI calls in the last minute and the last 24 hours (sliding windows) and refuses beyond the limits. */
final class AiBudget {

    private final int perMinute;
    private final int perDay;
    private final Deque<Long> lastMinute = new ArrayDeque<>();
    private final Deque<Long> lastDay = new ArrayDeque<>();

    AiBudget(int perMinute, int perDay) {
        this.perMinute = perMinute;
        this.perDay = perDay;
    }

    /** true and the call is counted, or false when a limit is reached. */
    synchronized boolean tryAcquire(long nowMs) {
        prune(lastMinute, nowMs - 60_000L);
        prune(lastDay, nowMs - 86_400_000L);
        if (lastMinute.size() >= perMinute || lastDay.size() >= perDay) {
            return false;
        }
        lastMinute.addLast(nowMs);
        lastDay.addLast(nowMs);
        return true;
    }

    private static void prune(Deque<Long> calls, long oldestAllowed) {
        while (!calls.isEmpty() && calls.peekFirst() <= oldestAllowed) {
            calls.removeFirst();
        }
    }
}