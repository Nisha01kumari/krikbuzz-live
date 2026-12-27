package com.krikbuzz.backend.auth;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

class AuthRateLimiterTest {

    private long now = 1_000_000;
    private final AuthRateLimiter limiter = new AuthRateLimiter(() -> now);

    private void failTenTimes(String email) {
        for (int i = 0; i < AuthRateLimiter.FAILED_LOGINS_PER_EMAIL; i++) {
            limiter.checkLogin("1.1.1.1", email);
            limiter.recordFailedLogin(email);
        }
    }

    @Test
    void locksAnEmailAfterTenFailedLogins() {
        failTenTimes("a@example.com");
        AuthRateLimiter.TooManyAttemptsException e = assertThrows(
                AuthRateLimiter.TooManyAttemptsException.class,
                () -> limiter.checkLogin("1.1.1.1", "a@example.com"));
        assertEquals(429, e.getStatusCode().value());
        assertNotNull(e.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
    }

    @Test
    void theEmailIsCaseInsensitive() {
        failTenTimes("A@Example.com");
        assertThrows(AuthRateLimiter.TooManyAttemptsException.class,
                () -> limiter.checkLogin("1.1.1.1", "a@example.com"));
    }

    @Test
    void otherEmailsAreNotAffected() {
        failTenTimes("a@example.com");
        assertDoesNotThrow(() -> limiter.checkLogin("1.1.1.1", "b@example.com"));
    }

    @Test
    void successfulLoginsAreNeverCounted() {
        for (int i = 0; i < 100; i++) {
            limiter.checkLogin("1.1.1.1", "a@example.com");     // no recordFailedLogin: they all worked
        }
        assertDoesNotThrow(() -> limiter.checkLogin("1.1.1.1", "a@example.com"));
    }

    @Test
    void theLockEndsAfterTheWindow() {
        failTenTimes("a@example.com");
        now += AuthRateLimiter.WINDOW_MS + 1;
        assertDoesNotThrow(() -> limiter.checkLogin("1.1.1.1", "a@example.com"));
    }

    @Test
    void anIpFloodIsBlocked() {
        for (int i = 0; i < AuthRateLimiter.REQUESTS_PER_IP; i++) {
            limiter.checkSignup("2.2.2.2");
        }
        assertThrows(AuthRateLimiter.TooManyAttemptsException.class, () -> limiter.checkSignup("2.2.2.2"));
        assertDoesNotThrow(() -> limiter.checkSignup("3.3.3.3"));
    }
}