package com.krikbuzz.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import tools.jackson.databind.json.JsonMapper;

/**
 * Contract tests: they call a RUNNING server exactly the way the brief describes.
 * They are skipped unless CONTRACT_BASE_URL is set, so a normal "mvnw test" does not need a server.
 *
 *   set CONTRACT_BASE_URL=http://localhost:8080          (or the Render URL)
 *   mvnw.cmd test -Dtest=ContractTest
 *
 * Optional (admin check): set CONTRACT_ADMIN_EMAIL and CONTRACT_ADMIN_PASSWORD in the same window.
 */
@EnabledIfEnvironmentVariable(named = "CONTRACT_BASE_URL", matches = ".+")
class ContractTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(30)).build();
    private static String base;

    @BeforeAll
    static void wakeServer() throws Exception {
        base = System.getenv("CONTRACT_BASE_URL").replaceAll("/+$", "");
        // A free Render instance may be asleep: the first call can take about a minute.
        Res r = call("GET", "/api/health", null, null, Duration.ofSeconds(120));
        assertEquals(200, r.status(), "server did not wake up");
    }

    // ---------------------------------------------------------------- health and auth

    @Test
    void healthIsOk() throws Exception {
        Res r = get("/api/health", null);
        assertEquals(200, r.status());
        assertEquals("ok", r.obj().get("status"));
    }

    @Test
    void signupAndLoginReturnTokenAndUser() throws Exception {
        User u = newUser();
        Res login = post("/api/auth/login", null, creds(u.email(), u.password()));
        assertEquals(200, login.status(), login.body());
        Map<?, ?> o = login.obj();
        assertNotNull(o.get("token"));
        Map<?, ?> user = (Map<?, ?>) o.get("user");
        assertEquals(u.email(), user.get("email"));
        assertEquals("fan", String.valueOf(user.get("role")).toLowerCase());
        assertFalse(login.body().toLowerCase().contains("password"), "never return a password or hash");
    }

    @Test
    void signupIgnoresARoleInTheBody() throws Exception {
        String email = "contract" + System.nanoTime() + "@example.com";
        String body = "{\"email\":\"%s\",\"password\":\"Contract-12345\",\"name\":\"Contract Test\",\"role\":\"admin\"}"
                .formatted(email);
        Res r = post("/api/auth/signup", null, body);
        assertTrue2xx(r);
        Map<?, ?> user = (Map<?, ?>) r.obj().get("user");
        assertEquals("fan", String.valueOf(user.get("role")).toLowerCase(), "mass assignment: role must be ignored");
    }

    @Test
    void duplicateEmailIs409AndBadInputIs400() throws Exception {
        User u = newUser();
        Res dup = post("/api/auth/signup", null, signupBody(u.email(), "Another-12345"));
        assertEquals(409, dup.status(), dup.body());
        Res shortPassword = post("/api/auth/signup", null, signupBody("contract" + System.nanoTime() + "@example.com", "short"));
        assertEquals(400, shortPassword.status(), shortPassword.body());
    }

    @Test
    void wrongCredentialsAre401() throws Exception {
        User u = newUser();
        assertEquals(401, post("/api/auth/login", null, creds(u.email(), "Wrong-password-1")).status());
        assertEquals(401, post("/api/auth/login", null, creds("nobody" + System.nanoTime() + "@example.com", "Whatever-123")).status());
    }

    @Test
    void protectedRoutesNeedAToken() throws Exception {
        assertEquals(401, get("/api/matches", null).status());
        assertEquals(401, post("/api/matches/demo/chat", null, "{\"text\":\"hi\"}").status());
    }

    // ---------------------------------------------------------------- matches and balls

    @Test
    void matchesListContainsTheDemoMatch() throws Exception {
        User u = newUser();
        Map<?, ?> demo = demoMatch(u.token());
        assertNotNull(demo.get("scoreboard"));
    }

    @Test
    void ballsSinceReturnsOrderedBallsAfterTheCursor() throws Exception {
        User u = newUser();
        long since = latestSeq() - 5;
        Res r = get("/api/matches/demo/balls?since=" + since, u.token());
        assertEquals(200, r.status(), r.body());
        List<?> balls = (List<?>) r.obj().get("balls");
        assertTrue(balls.size() >= 5, "expected at least 5 balls after the cursor");
        long previous = since;
        for (Object o : balls) {
            long seq = seq((Map<?, ?>) o);
            assertTrue(seq > previous, "seq must be increasing and after the cursor");
            previous = seq;
        }
    }

    @Test
    void ballsEndpointRejectsBadInput() throws Exception {
        User u = newUser();
        assertEquals(404, get("/api/matches/nope/balls?since=0", u.token()).status());
        assertEquals(400, get("/api/matches/demo/balls?since=abc", u.token()).status());
    }

    // ---------------------------------------------------------------- websocket

    @Test
    void liveSocketDeliversBallsWithIncreasingSeq() throws Exception {
        Collector c = new Collector();
        WebSocket ws = open(null, c);
        try {
            List<Map<?, ?>> balls = waitForBalls(c, 3, 30);
            assertTrue(balls.size() >= 3, "expected 3 live balls within 30 s, got " + balls.size());
            assertIncreasing(balls);
        } finally {
            ws.sendClose(WebSocket.NORMAL_CLOSURE, "done");
        }
    }

    @Test
    void reconnectWithSinceReplaysMissedBallsInOrder() throws Exception {
        long last = latestSeq();
        Collector c = new Collector();
        WebSocket ws = open(last - 3, c);
        try {
            List<Map<?, ?>> balls = waitForBalls(c, 3, 20);
            assertTrue(balls.size() >= 3, "replay did not arrive");
            assertEquals(last - 2, seq(balls.get(0)));
            assertEquals(last - 1, seq(balls.get(1)));
            assertEquals(last, seq(balls.get(2)));
            assertIncreasing(balls);
        } finally {
            ws.sendClose(WebSocket.NORMAL_CLOSURE, "done");
        }
    }

    // ---------------------------------------------------------------- predictions and leaderboard

    @Test
    void predictionsAreValidatedAndOnlyOncePerOver() throws Exception {
        User u = newUser();
        Map<?, ?> sb = (Map<?, ?>) demoMatch(u.token()).get("scoreboard");
        List<?> current = (List<?>) sb.get("currentOver");
        assumeTrue(current != null && !current.isEmpty() && !Boolean.TRUE.equals(sb.get("isInningsOver")),
                "innings is changing, run the test again");
        Map<?, ?> lastBall = (Map<?, ?>) current.get(current.size() - 1);
        int innings = ((Number) lastBall.get("innings")).intValue();
        int over = ((Number) lastBall.get("over")).intValue() + 3;           // a safe future over (0-based)
        assumeTrue(over < 20, "too close to the end of the innings, run the test again");

        String path = "/api/matches/demo/predictions";
        Res first = post(path, u.token(), prediction(innings, over, "6-10"));
        assertEquals(201, first.status(), first.body());
        Res again = post(path, u.token(), prediction(innings, over, "0-5"));
        assertEquals(409, again.status(), again.body());
        assertEquals("already_predicted", again.obj().get("error"));

        assertEquals(400, post(path, u.token(), prediction(innings, over + 1, "banana")).status());
        assertEquals(400, post(path, u.token(), prediction(innings, 20, "6-10")).status());
    }

    @Test
    void leaderboardIsAnArray() throws Exception {
        User u = newUser();
        Res r = get("/api/matches/demo/leaderboard", u.token());
        assertEquals(200, r.status(), r.body());
        assertNotNull(r.arr());
    }

    // ---------------------------------------------------------------- chat

    @Test
    void aNormalChatMessageIsAccepted() throws Exception {
        User u = newUser();
        Res r = post("/api/matches/demo/chat", u.token(), "{\"text\":\"Contract test message\"}");
        assertTrue2xx(r);
    }

    @Test
    void anAbusiveChatMessageIs422() throws Exception {
        User u = newUser();
        Res r = post("/api/matches/demo/chat", u.token(), "{\"text\":\"fuck you\"}");
        assertEquals(422, r.status(), r.body());
    }

    @Test
    void aBurstOfMessagesGets429() throws Exception {
        User u = newUser();
        // Abusive text, so the local filter blocks it and the AI is never called.
        // The rate limit is checked before moderation, so the extra requests get 429.
        HttpRequest request = request("POST", "/api/matches/demo/chat", u.token(),
                "{\"text\":\"fuck you\"}", Duration.ofSeconds(30));
        List<CompletableFuture<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            calls.add(HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenApply(HttpResponse::statusCode));
        }
        int tooMany = 0;
        for (CompletableFuture<Integer> call : calls) {
            int status = call.get(60, TimeUnit.SECONDS);
            assertTrue(status == 422 || status == 429, "unexpected status " + status);
            if (status == 429) {
                tooMany++;
            }
        }
        assertTrue(tooMany >= 1, "7 messages at once must trigger the rate limit (5 per 10 s)");
    }

    // ---------------------------------------------------------------- ask and simulate

    @Test
    void askReturnsAnAnswer() throws Exception {
        User u = newUser();
        Res r = post("/api/matches/demo/ask", u.token(), "{\"question\":\"What is the current score?\"}");
        assertEquals(200, r.status(), r.body());
        Object answer = r.obj().get("answer");
        assertTrue(answer instanceof String s && !s.isBlank(), "answer must be a non-empty string");
    }

    @Test
    void simulateIsAdminOnly() throws Exception {
        assertEquals(401, post("/api/matches/demo/simulate", null, "{}").status());
        User fan = newUser();
        assertEquals(403, post("/api/matches/demo/simulate", fan.token(), "{}").status());
    }

    @Test
    void adminCanSimulate() throws Exception {
        String email = System.getenv("CONTRACT_ADMIN_EMAIL");
        String password = System.getenv("CONTRACT_ADMIN_PASSWORD");
        assumeTrue(email != null && password != null, "admin credentials not set, skipping");
        Res login = post("/api/auth/login", null, creds(email, password));
        assertEquals(200, login.status(), "admin login failed");
        String token = (String) login.obj().get("token");
        assertEquals(200, post("/api/matches/demo/simulate", token, "{}").status());
    }

    // ---------------------------------------------------------------- helpers

    private record Res(int status, String body) {
        Map<?, ?> obj() {
            return JSON.readValue(body, Map.class);
        }

        List<?> arr() {
            return JSON.readValue(body, List.class);
        }
    }

    private record User(String email, String password, String token) {
    }

    private static HttpRequest request(String method, String path, String token, String json, Duration timeout) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path)).timeout(timeout);
        if (token != null) {
            b.header("Authorization", "Bearer " + token);
        }
        if (json != null) {
            b.header("Content-Type", "application/json");
            b.method(method, HttpRequest.BodyPublishers.ofString(json));
        } else {
            b.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return b.build();
    }

    private static Res call(String method, String path, String token, String json, Duration timeout) throws Exception {
        HttpResponse<String> r = HTTP.send(request(method, path, token, json, timeout),
                HttpResponse.BodyHandlers.ofString());
        return new Res(r.statusCode(), r.body());
    }

    private static Res get(String path, String token) throws Exception {
        return call("GET", path, token, null, Duration.ofSeconds(30));
    }

    private static Res post(String path, String token, String json) throws Exception {
        return call("POST", path, token, json, Duration.ofSeconds(30));
    }

    private static void assertTrue2xx(Res r) {
        assertTrue(r.status() >= 200 && r.status() < 300, "status " + r.status() + " body " + r.body());
    }

    private static String creds(String email, String password) {
        return "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password);
    }

    private static String signupBody(String email, String password) {
        return "{\"email\":\"%s\",\"password\":\"%s\",\"name\":\"Contract Test\"}".formatted(email, password);
    }

    private static String prediction(int innings, int over, String bucket) {
        return "{\"innings\":%d,\"over\":%d,\"bucket\":\"%s\"}".formatted(innings, over, bucket);
    }

    /** Signs up a fresh throwaway fan and returns the token from the signup response. */
    private static User newUser() throws Exception {
        String email = "contract" + System.nanoTime() + "@example.com";
        String password = "Contract-" + System.nanoTime();
        Res r = post("/api/auth/signup", null, signupBody(email, password));
        assertTrue2xx(r);
        String token = (String) r.obj().get("token");
        assertNotNull(token, "signup must return a token");
        return new User(email, password, token);
    }

    private static Map<?, ?> demoMatch(String token) throws Exception {
        Res r = get("/api/matches", token);
        assertEquals(200, r.status(), r.body());
        for (Object o : r.arr()) {
            Map<?, ?> m = (Map<?, ?>) o;
            if ("demo".equals(m.get("id"))) {
                return m;
            }
        }
        throw new AssertionError("the demo match is missing from GET /api/matches");
    }

    private static long seq(Map<?, ?> message) {
        return ((Number) message.get("seq")).longValue();
    }

    private static void assertIncreasing(List<Map<?, ?>> balls) {
        long previous = Long.MIN_VALUE;
        for (Map<?, ?> b : balls) {
            long s = seq(b);
            assertTrue(s > previous, "seq must strictly increase, saw " + s + " after " + previous);
            previous = s;
        }
    }

    /** Collects every JSON message the server sends on a WebSocket. */
    private static class Collector implements WebSocket.Listener {
        private final List<Map<?, ?>> messages = new CopyOnWriteArrayList<>();
        private final StringBuilder partial = new StringBuilder();

        @Override
        public void onOpen(WebSocket ws) {
            ws.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                try {
                    messages.add(JSON.readValue(partial.toString(), Map.class));
                } catch (Exception ignored) {
                    // not JSON: ignore
                }
                partial.setLength(0);
            }
            ws.request(1);
            return null;
        }

        List<Map<?, ?>> balls() {
            List<Map<?, ?>> out = new ArrayList<>();
            for (Map<?, ?> m : messages) {
                if ("ball".equals(m.get("type"))) {
                    out.add(m);
                }
            }
            return out;
        }
    }

    private static WebSocket open(Long since, Collector collector) throws Exception {
        String url = base.replaceFirst("^http", "ws") + "/ws?matchId=demo" + (since == null ? "" : "&since=" + since);
        return HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(30))
                .buildAsync(URI.create(url), collector).get(30, TimeUnit.SECONDS);
    }

    private static List<Map<?, ?>> waitForBalls(Collector c, int count, int seconds) throws InterruptedException {
        long deadline = System.currentTimeMillis() + seconds * 1000L;
        while (System.currentTimeMillis() < deadline) {
            if (c.balls().size() >= count) {
                return c.balls();
            }
            Thread.sleep(100);
        }
        return c.balls();
    }

    /** Opens a live socket and returns the seq of the first ball that arrives. */
    private static long latestSeq() throws Exception {
        Collector c = new Collector();
        WebSocket ws = open(null, c);
        try {
            List<Map<?, ?>> balls = waitForBalls(c, 1, 30);
            assertFalse(balls.isEmpty(), "no live ball within 30 s");
            return seq(balls.get(0));
        } finally {
            ws.sendClose(WebSocket.NORMAL_CLOSURE, "done");
        }
    }
}