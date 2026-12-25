package com.krikbuzz.backend.ws;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.krikbuzz.backend.match.Ball;
import com.krikbuzz.backend.match.BallRepository;
import com.krikbuzz.backend.match.MatchRepository;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;

/** Real handler + real hub + real ClientConnection. Only the DB and the socket are fake. */
class MatchSocketHandlerTest {

    private final BallRepository balls = mock(BallRepository.class);
    private final MatchRepository matches = mock(MatchRepository.class);
    private final MatchHub hub = new MatchHub(JsonMapper.builder().build());
    private final MatchSocketHandler handler = new MatchSocketHandler(hub, balls, matches);

    // ---------- helpers ----------

    private static Ball ball(long seq) {
        return new Ball("demo", seq, 1, 0, 0, "Aarav", "Mason",
                1, "none", 0, true, false, null, 1000L);
    }

    private void demoMatchExists() {
        when(matches.findById("demo")).thenReturn(Optional.of(
                new MatchRepository.MatchInfo("demo", "India", "Australia", "live", 1, 20)));
    }

    private WebSocketSession fakeSession(String uri) throws Exception {
        WebSocketSession s = mock(WebSocketSession.class);
        when(s.getId()).thenReturn("s1");
        when(s.getUri()).thenReturn(new URI(uri));
        when(s.getAttributes()).thenReturn(new HashMap<>());
        when(s.isOpen()).thenReturn(true);
        return s;
    }

    /** Remembers every payload the fan receives. */
    private List<String> recordSends(WebSocketSession s) throws Exception {
        List<String> sent = new CopyOnWriteArrayList<>();
        doAnswer(inv -> {
            WebSocketMessage<?> m = inv.getArgument(0);
            sent.add(m.getPayload().toString());
            return null;
        }).when(s).sendMessage(any());
        return sent;
    }

    private static List<Long> seqsOf(List<String> sent) {
        Pattern p = Pattern.compile("\"seq\":(\\d+)");
        List<Long> out = new ArrayList<>();
        for (String payload : sent) {
            if (!payload.contains("\"type\":\"ball\"")) {
                continue;                       // skip the hello message
            }
            Matcher m = p.matcher(payload);
            if (m.find()) {
                out.add(Long.parseLong(m.group(1)));
            }
        }
        return out;
    }

    /** The sender thread is asynchronous, so wait a little, then compare exactly. */
    private static void awaitSeqs(List<String> sent, List<Long> expected) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline && seqsOf(sent).size() < expected.size()) {
            Thread.sleep(20);
        }
        Thread.sleep(200);                      // give a wrongly duplicated ball time to show up
        assertEquals(expected, seqsOf(sent));
    }

    // ---------- tests ----------

    @Test
    void replaysMissedBallsThenGoesLive() throws Exception {
        demoMatchExists();
        when(balls.findSince("demo", 2L, 500)).thenReturn(List.of(ball(3), ball(4), ball(5)));
        WebSocketSession s = fakeSession("ws://localhost/ws?matchId=demo&since=2");
        List<String> sent = recordSends(s);

        handler.afterConnectionEstablished(s);
        hub.broadcast(ball(6));                 // a live ball after the replay

        awaitSeqs(sent, List.of(3L, 4L, 5L, 6L));
    }

    @Test
    void ballBroadcastWhileReplayingIsNotLost() throws Exception {
        demoMatchExists();
        // ball 6 is broadcast in the middle of the replay and is NOT in the DB read
        when(balls.findSince("demo", 2L, 500)).thenAnswer(inv -> {
            hub.broadcast(ball(6));
            return List.of(ball(3), ball(4), ball(5));
        });
        WebSocketSession s = fakeSession("ws://localhost/ws?matchId=demo&since=2");
        List<String> sent = recordSends(s);

        handler.afterConnectionEstablished(s);

        awaitSeqs(sent, List.of(3L, 4L, 5L, 6L));
    }

    @Test
    void ballSeenInBothReplayAndBroadcastIsSentOnce() throws Exception {
        demoMatchExists();
        // ball 5 is both broadcast live AND returned by the DB read
        when(balls.findSince("demo", 2L, 500)).thenAnswer(inv -> {
            hub.broadcast(ball(5));
            return List.of(ball(3), ball(4), ball(5));
        });
        WebSocketSession s = fakeSession("ws://localhost/ws?matchId=demo&since=2");
        List<String> sent = recordSends(s);

        handler.afterConnectionEstablished(s);

        awaitSeqs(sent, List.of(3L, 4L, 5L));
    }

    @Test
    void longReplayIsSentInChunksOf500() throws Exception {
        demoMatchExists();
        when(balls.findSince(eq("demo"), anyLong(), eq(500))).thenAnswer(inv -> {
            long since = inv.getArgument(1);
            List<Ball> chunk = new ArrayList<>();
            for (long seq = since + 1; seq <= Math.min(since + 500, 1200); seq++) {
                chunk.add(ball(seq));
            }
            return chunk;
        });
        WebSocketSession s = fakeSession("ws://localhost/ws?matchId=demo&since=0");
        List<String> sent = recordSends(s);

        handler.afterConnectionEstablished(s);

        awaitSeqs(sent, LongStream.rangeClosed(1, 1200).boxed().toList());
        verify(balls).findSince("demo", 0L, 500);
        verify(balls).findSince("demo", 500L, 500);
        verify(balls).findSince("demo", 1000L, 500);
    }

    @Test
    void missingMatchIdIsClosedWithBadData() throws Exception {
        WebSocketSession s = fakeSession("ws://localhost/ws");

        handler.afterConnectionEstablished(s);

        verify(s).close(argThat((CloseStatus st) -> st.getCode() == CloseStatus.BAD_DATA.getCode()));
    }

    @Test
    void badSinceIsClosedWithBadData() throws Exception {
        WebSocketSession s = fakeSession("ws://localhost/ws?matchId=demo&since=abc");

        handler.afterConnectionEstablished(s);

        verify(s).close(argThat((CloseStatus st) -> st.getCode() == CloseStatus.BAD_DATA.getCode()));
        assertEquals(0, hub.size("demo"));
    }

    @Test
    void unknownMatchIsClosedAndNotRegistered() throws Exception {
        when(matches.findById("nope")).thenReturn(Optional.empty());
        WebSocketSession s = fakeSession("ws://localhost/ws?matchId=nope&since=0");

        handler.afterConnectionEstablished(s);

        verify(s).close(argThat((CloseStatus st) -> st.getCode() == CloseStatus.BAD_DATA.getCode()));
        assertEquals(0, hub.size("nope"));
    }

    @Test
    void disconnectRemovesTheFanFromTheRoom() throws Exception {
        demoMatchExists();
        WebSocketSession s = fakeSession("ws://localhost/ws?matchId=demo&since=0");

        handler.afterConnectionEstablished(s);
        assertEquals(1, hub.size("demo"));

        handler.afterConnectionClosed(s, CloseStatus.NORMAL);
        assertEquals(0, hub.size("demo"));
    }
    @Test
    void withoutSinceTheFanGetsOnlyLiveBalls() throws Exception {
        demoMatchExists();
        WebSocketSession s = fakeSession("ws://localhost/ws?matchId=demo");
        List<String> sent = recordSends(s);

        handler.afterConnectionEstablished(s);
        hub.broadcast(ball(9));

        awaitSeqs(sent, List.of(9L));
        verify(balls, never()).findSince(anyString(), anyLong(), anyInt());   // no history was read
    }

    @Test
    void messageIsFlatWithSeqAtTheTopLevel() {
        String payload = hub.toMessage(ball(7)).getPayload();

        assertTrue(payload.startsWith("{\"type\":\"ball\",\"matchId\":\"demo\",\"seq\":7,"));
    }
}