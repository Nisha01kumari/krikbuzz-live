package com.krikbuzz.backend.auth;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Protects signup and login:
 *  - per email: after 10 FAILED logins in a minute, that email is locked for the rest of the minute
 *    (stops password guessing; successful logins are never counted);
 *  - per IP: a generous flood limit on all auth requests (BCrypt is slow on purpose, so a flood would
 *    keep the CPU busy). The IP limit is loose because many fans can share one network.
 * In memory, so it is per server instance and resets on restart.
 */
@Component
public class AuthRateLimiter {

    static final int FAILED_LOGINS_PER_EMAIL = 10;
    static final int REQUESTS_PER_IP = 600;
    static final long WINDOW_MS = 60_000;
    private static final int MAX_KEYS = 10_000;          // memory cap: random emails cannot grow the map forever

    private final LongSupplier clock;
    private final Window failedByEmail = new Window(FAILED_LOGINS_PER_EMAIL);
    private final Window requestsByIp = new Window(REQUESTS_PER_IP);

    @Autowired
    public AuthRateLimiter() {
        this(System::currentTimeMillis);
    }

    AuthRateLimiter(LongSupplier clock) {
        this.clock = clock;
    }

    public void checkSignup(String ip) {
        enforce(requestsByIp.acquire(key(ip), clock.getAsLong()));
    }

    /** Call before checking the password. Throws 429 when the IP or the email is over its limit. */
    public void checkLogin(String ip, String email) {
        long now = clock.getAsLong();
        enforce(requestsByIp.acquire(key(ip), now));
        enforce(failedByEmail.waitSeconds(key(email), now));
    }

    /** Call after a wrong password. */
    public void recordFailedLogin(String email) {
        failedByEmail.record(key(email), clock.getAsLong());
    }

    private static String key(String value) {
        return value == null ? "unknown" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static void enforce(long waitSeconds) {
        if (waitSeconds > 0) {
            throw new TooManyAttemptsException(waitSeconds);
        }
    }

    /** 429 with a Retry-After header. ApiExceptionHandler turns it into {"error":"rate_limited"}. */
    static final class TooManyAttemptsException extends ResponseStatusException {
        private final long retryAfterSeconds;

        TooManyAttemptsException(long retryAfterSeconds) {
            super(HttpStatus.TOO_MANY_REQUESTS, "rate_limited");
            this.retryAfterSeconds = retryAfterSeconds;
        }

        @Override
        public HttpHeaders getHeaders() {
            HttpHeaders headers = new HttpHeaders();
            headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
            return headers;
        }
    }

    /** Sliding window: remembers the time of each hit per key and forgets hits older than one minute. */
    private static final class Window {
        private final int limit;
        private final Map<String, Deque<Long>> hits = new HashMap<>();

        Window(int limit) {
            this.limit = limit;
        }

        /** 0 when under the limit, otherwise the seconds until the oldest hit expires. */
        synchronized long waitSeconds(String key, long now) {
            Deque<Long> q = hits.get(key);
            if (q == null) {
                return 0;
            }
            while (!q.isEmpty() && now - q.peekFirst() >= WINDOW_MS) {
                q.pollFirst();
            }
            if (q.size() < limit) {
                return 0;
            }
            return Math.max(1, (q.peekFirst() + WINDOW_MS - now + 999) / 1000);
        }

        synchronized void record(String key, long now) {
            if (hits.size() > MAX_KEYS) {
                hits.values().removeIf(q -> q.isEmpty() || now - q.peekLast() >= WINDOW_MS);
            }
            hits.computeIfAbsent(key, k -> new ArrayDeque<>()).addLast(now);
        }

        /** Checks the limit and, when allowed, records this hit. */
        synchronized long acquire(String key, long now) {
            long wait = waitSeconds(key, now);
            if (wait == 0) {
                record(key, now);
            }
            return wait;
        }
    }
}