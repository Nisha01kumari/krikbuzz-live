package com.krikbuzz.backend.ws;

import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

class ClientConnectionTest {

    private WebSocketSession fakeSession() {
        WebSocketSession s = mock(WebSocketSession.class);
        when(s.getId()).thenReturn("s1");
        return s;
    }

    @Test
    void liveBallsAreSentInOrder() throws Exception {
        WebSocketSession s = fakeSession();
        ClientConnection c = new ClientConnection(s, 0);
        TextMessage m1 = new TextMessage("1");
        TextMessage m2 = new TextMessage("2");
        TextMessage m3 = new TextMessage("3");

        c.goLive();
        c.deliverLive(1, m1);
        c.deliverLive(2, m2);
        c.deliverLive(3, m3);

        InOrder order = inOrder(s);
        order.verify(s, timeout(2000)).sendMessage(m1);
        order.verify(s, timeout(2000)).sendMessage(m2);
        order.verify(s, timeout(2000)).sendMessage(m3);
    }

    @Test
    void ballSeenInReplayAndBufferIsSentOnlyOnce() throws Exception {
        WebSocketSession s = fakeSession();
        ClientConnection c = new ClientConnection(s, 0);
        TextMessage m1 = new TextMessage("1");
        TextMessage m2 = new TextMessage("2");
        TextMessage m3 = new TextMessage("3");
        TextMessage m4 = new TextMessage("4");

        c.deliverReplay(1, m1);
        c.deliverLive(2, m2);       // broadcast arrived first: goes to the buffer
        c.deliverLive(3, m3);
        c.deliverReplay(2, m2);     // replay also delivers ball 2
        c.deliverLive(4, m4);
        c.goLive();

        InOrder order = inOrder(s);
        order.verify(s).sendMessage(m1);
        order.verify(s).sendMessage(m2);
        order.verify(s, timeout(2000)).sendMessage(m3);
        order.verify(s, timeout(2000)).sendMessage(m4);
        verify(s, times(1)).sendMessage(m2);     // ball 2 was NOT sent twice
    }

    @Test
    void slowFanNeverBlocksTheBroadcaster() throws Exception {
        WebSocketSession s = fakeSession();
        CountDownLatch release = new CountDownLatch(1);
        // every send waits until we release it: this fan is stuck
        doAnswer(inv -> {
            release.await();
            return null;
        }).when(s).sendMessage(any());

        ClientConnection c = new ClientConnection(s, 0);
        c.goLive();

        // 400 balls offered to a stuck fan must finish fast and must not wait for the network
        assertTimeoutPreemptively(Duration.ofSeconds(3), () -> {
            for (int seq = 1; seq <= 400; seq++) {
                c.deliverLive(seq, new TextMessage("b" + seq));
            }
        });

        verify(s, timeout(2000)).close(any(CloseStatus.class));
        assertTrue(c.isClosed());
        release.countDown();
    }
}