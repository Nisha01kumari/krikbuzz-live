package com.krikbuzz.backend.ws;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PingMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.ObjectMapper;

class MatchHubTest {

    private MatchHub hub() {
        // heartbeat never serializes a ball, so a mock mapper is enough
        return new MatchHub(mock(ObjectMapper.class));
    }

    private WebSocketSession fakeSession() {
        WebSocketSession s = mock(WebSocketSession.class);
        when(s.getId()).thenReturn("s1");
        return s;
    }

    @Test
    void silentFanIsDroppedAfterTheTimeout() throws Exception {
        MatchHub hub = hub();
        WebSocketSession s = fakeSession();
        hub.register("demo", new ClientConnection(s, 0));

        // pretend a lot of time has passed without any pong
        long muchLater = System.currentTimeMillis() + MatchHub.HEARTBEAT_TIMEOUT_MS + 5_000;
        hub.checkConnections(muchLater);

        verify(s, timeout(2000)).close(any(CloseStatus.class));
        assertEquals(0, hub.size("demo"));
    }

    @Test
    void liveFanGetsAPingAndStays() throws Exception {
        MatchHub hub = hub();
        WebSocketSession s = fakeSession();
        hub.register("demo", new ClientConnection(s, 0));

        hub.checkConnections(System.currentTimeMillis());

        verify(s, timeout(2000)).sendMessage(any(PingMessage.class));
        assertEquals(1, hub.size("demo"));
        verify(s, never()).close(any(CloseStatus.class));
    }

    @Test
    void fanExactlyAtTheLimitIsNotDropped() {
        MatchHub hub = hub();
        ClientConnection c = new ClientConnection(fakeSession(), 0);
        hub.register("demo", c);

        // the rule is "more than the timeout", so exactly the timeout is still alive
        hub.checkConnections(c.lastSeen() + MatchHub.HEARTBEAT_TIMEOUT_MS);

        assertEquals(1, hub.size("demo"));
    }
}