package com.krikbuzz.backend.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-that-is-long-enough-32";
    private final JwtService jwt = new JwtService(SECRET, 60);

    @Test
    void issuedTokenCanBeParsed() {
        String token = jwt.issue(7, "fan");
        AuthUser user = jwt.parse(token).orElseThrow();
        assertEquals(7, user.id());
        assertEquals("fan", user.role());
    }

    @Test
    void changingTheRoleInsideTheTokenIsRejected() {
        // An attacker edits the payload to turn "fan" into "admin" but cannot re-sign it.
        String[] parts = jwt.issue(7, "fan").split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)
                .replace("\"fan\"", "\"admin\"");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String forged = parts[0] + "." + forgedPayload + "." + parts[2];
        assertTrue(jwt.parse(forged).isEmpty());
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        JwtService other = new JwtService("a-completely-different-secret-32-chars!", 60);
        assertTrue(jwt.parse(other.issue(7, "fan")).isEmpty());
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService shortLived = new JwtService(SECRET, -1); // expires one minute ago
        assertTrue(jwt.parse(shortLived.issue(7, "fan")).isEmpty());
    }

    @Test
    void garbageIsRejected() {
        assertTrue(jwt.parse("not-a-token").isEmpty());
    }

    @Test
    void shortSecretStopsTheApp() {
        assertThrows(IllegalStateException.class, () -> new JwtService("too-short", 60));
    }
}
