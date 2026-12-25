package com.krikbuzz.backend.ws;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

class ClientConnectionEventTest {

    private final List<String> sent = Collections.synchronizedList(new ArrayList<>());

    private WebSocketSession recordingSession() throws Exception {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn("s1");
        doAnswer(inv -> {
            sent.add(((TextMessage) inv.getArgument(0)).getPayload());
            return null;
        }).when(session).sendMessage(any(TextMessage.class));
        return session;
    }

    private void awaitSent(int count) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3000;
        while (sent.size() < count && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
    }

    @Test
    void eventsAreSentInOrderWithBallsAndDoNotMoveLastSent() throws Exception {
        ClientConnection fan = new ClientConnection(recordingSession(), 5);
        fan.goLive();

        fan.deliverLive(6, new TextMessage("ball6"));
        fan.deliverEvent(new TextMessage("leaderboard"));
        fan.deliverLive(7, new TextMessage("ball7"));

        awaitSent(3);
        assertEquals(List.of("ball6", "leaderboard", "ball7"), sent);
    }

    @Test
    void fanStillReplayingDoesNotGetEvents() throws Exception {
        ClientConnection fan = new ClientConnection(recordingSession(), 0);

        fan.deliverEvent(new TextMessage("leaderboard"));   // not live yet: ignored
        fan.goLive();
        fan.deliverLive(1, new TextMessage("ball1"));

        awaitSent(1);
        assertEquals(List.of("ball1"), sent);
    }
}
