package com.krikbuzz.backend.ws;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.json.JsonMapper;

class MatchHubEventTest {

    private final List<String> sent = Collections.synchronizedList(new ArrayList<>());
    private final MatchHub hub = new MatchHub(JsonMapper.builder().build());

    private ClientConnection liveFan(String matchId) throws Exception {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn("s1");
        doAnswer(inv -> {
            sent.add(((TextMessage) inv.getArgument(0)).getPayload());
            return null;
        }).when(session).sendMessage(any(TextMessage.class));
        ClientConnection fan = new ClientConnection(session, 0);
        hub.register(matchId, fan);
        fan.goLive();
        return fan;
    }

    @Test
    void liveFanGetsTheEventAsFlatJson() throws Exception {
        liveFan("demo");

        hub.broadcastEvent("demo", "leaderboard", Map.of());

        long deadline = System.currentTimeMillis() + 3000;
        while (sent.isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        assertEquals(List.of("{\"type\":\"leaderboard\"}"), sent);
    }

    @Test
    void fansOfAnotherMatchDoNotGetIt() throws Exception {
        liveFan("demo");

        hub.broadcastEvent("other", "leaderboard", Map.of());

        Thread.sleep(300);
        assertTrue(sent.isEmpty());
    }
}