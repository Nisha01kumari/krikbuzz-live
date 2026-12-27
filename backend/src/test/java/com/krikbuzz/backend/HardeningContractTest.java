package com.krikbuzz.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * Checks the hardening on a RUNNING server (local or Render).
 * Run: set CONTRACT_BASE_URL=http://localhost:8080 and then mvnw.cmd test -Dtest=HardeningContractTest
 */
@EnabledIfEnvironmentVariable(named = "CONTRACT_BASE_URL", matches = ".+")
class HardeningContractTest {

    private static final String BASE = System.getenv("CONTRACT_BASE_URL");
    private final HttpClient client = HttpClient.newHttpClient();

    private HttpResponse<String> send(String method, String path, String json) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(BASE + path))
                .header("Content-Type", "application/json");
        if (json == null) {
            b.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            b.method(method, HttpRequest.BodyPublishers.ofString(json));
        }
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void securityHeadersArePresent() throws Exception {
        HttpResponse<String> res = send("GET", "/api/health", null);

        assertEquals(200, res.statusCode());
        assertEquals("nosniff", res.headers().firstValue("x-content-type-options").orElse(""));
        assertEquals("DENY", res.headers().firstValue("x-frame-options").orElse(""));
        assertEquals("no-referrer", res.headers().firstValue("referrer-policy").orElse(""));
        String csp = res.headers().firstValue("content-security-policy").orElse("");
        assertTrue(csp.contains("default-src 'self'"), "CSP header missing or wrong: " + csp);
    }

    @Test
    void anOversizedBodyIsRefusedWith413() throws Exception {
        String big = "x".repeat(20_000);

        HttpResponse<String> res = send("POST", "/api/matches/demo/chat", "{\"text\":\"" + big + "\"}");

        assertEquals(413, res.statusCode());
        assertTrue(res.body().contains("payload_too_large"), res.body());
    }

    @Test
    void repeatedWrongPasswordsForOneEmailGet429() throws Exception {
        String email = "hardening-" + System.nanoTime() + "@example.com";
        HttpResponse<String> signup = send("POST", "/api/auth/signup",
                "{\"email\":\"" + email + "\",\"password\":\"Test@12345\",\"name\":\"Hardening Test\"}");
        assertEquals(200, signup.statusCode(), signup.body());

        int first401 = 0;
        int got429 = 0;
        String retryAfter = null;
        for (int i = 0; i < 14; i++) {
            HttpResponse<String> res = send("POST", "/api/auth/login",
                    "{\"email\":\"" + email + "\",\"password\":\"wrong-password-" + i + "\"}");
            if (res.statusCode() == 401) {
                first401++;
            } else if (res.statusCode() == 429) {
                got429++;
                retryAfter = res.headers().firstValue("retry-after").orElse(null);
            }
        }

        assertEquals(10, first401, "exactly 10 wrong passwords should be answered with 401");
        assertEquals(4, got429, "the next 4 attempts should be blocked with 429");
        assertTrue(retryAfter != null && Integer.parseInt(retryAfter) > 0, "429 needs a Retry-After header");
    }
}