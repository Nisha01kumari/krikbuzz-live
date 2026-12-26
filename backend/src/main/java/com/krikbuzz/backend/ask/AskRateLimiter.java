package com.krikbuzz.backend.ask;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** Sliding window: a fan may ask at most 3 questions in any 20 seconds. Every question can cost an AI call. */
@Component
public class AskRateLimiter {

    static final int MAX_QUESTIONS = 3;
    static final long WINDOW_MS = 20_000;

    private final Map<Long, Deque<Long>> asked = new ConcurrentHashMap<>();

    /** Returns 0 if the fan may ask now (and counts it), otherwise the whole seconds to wait (Retry-After). */
    public long tryAcquire(long userId, long nowMs) {
        Deque<Long> times = asked.computeIfAbsent(userId, id -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && nowMs - times.peekFirst() >= WINDOW_MS) {
                times.pollFirst();
            }
            if (times.size() >= MAX_QUESTIONS) {
                long waitMs = WINDOW_MS - (nowMs - times.peekFirst());
                return Math.max(1, (waitMs + 999) / 1000);
            }
            times.addLast(nowMs);
            return 0;
        }
    }
}