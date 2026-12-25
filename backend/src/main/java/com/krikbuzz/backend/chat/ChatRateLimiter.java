package com.krikbuzz.backend.chat;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** Sliding window: a fan may send at most 5 chat messages in any 10 seconds. */
@Component
public class ChatRateLimiter {

    static final int MAX_MESSAGES = 5;
    static final long WINDOW_MS = 10_000;

    // fan id -> the times of that fan's recent messages, oldest first
    private final Map<Long, Deque<Long>> sent = new ConcurrentHashMap<>();

    /**
     * Returns 0 if the fan may send now (the message is counted),
     * otherwise how many whole seconds the fan must wait (the Retry-After value).
     * The time is a parameter so a test can pretend that time has passed.
     */
    public long tryAcquire(long userId, long nowMs) {
        Deque<Long> times = sent.computeIfAbsent(userId, id -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && nowMs - times.peekFirst() >= WINDOW_MS) {
                times.pollFirst();                      // too old, it left the window
            }
            if (times.size() >= MAX_MESSAGES) {
                long waitMs = WINDOW_MS - (nowMs - times.peekFirst());
                return Math.max(1, (waitMs + 999) / 1000);      // round up to whole seconds
            }
            times.addLast(nowMs);
            return 0;
        }
    }
}