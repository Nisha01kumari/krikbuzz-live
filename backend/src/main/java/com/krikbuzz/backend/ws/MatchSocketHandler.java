package com.krikbuzz.backend.ws;

import com.krikbuzz.backend.match.Ball;
import com.krikbuzz.backend.match.BallRepository;
import com.krikbuzz.backend.match.MatchRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PongMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class MatchSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(MatchSocketHandler.class);
    private static final String MATCH_ID = "matchId";
    private static final String CLIENT = "client";
    static final int REPLAY_CHUNK = 500;
    static final int SEND_TIME_LIMIT_MS = 10_000;
    static final int BUFFER_LIMIT_BYTES = 64 * 1024;

    private final MatchHub hub;
    private final BallRepository balls;
    private final MatchRepository matches;

    public MatchSocketHandler(MatchHub hub, BallRepository balls, MatchRepository matches) {
        this.hub = hub;
        this.balls = balls;
        this.matches = matches;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        var params = UriComponentsBuilder.fromUri(session.getUri()).build().getQueryParams();
        String matchId = params.getFirst("matchId");
        String sinceText = params.getFirst("since");

        long since = 0;
        if (sinceText != null) {
            try {
                since = Long.parseLong(sinceText);
            } catch (NumberFormatException e) {
                since = -1;
            }
        }
        boolean wantsReplay = sinceText != null;     // no since in the URL = live balls only

        if (matchId == null || matchId.isBlank() || since < 0) {
            session.close(CloseStatus.BAD_DATA.withReason("matchId required, since must be a non-negative integer"));
            return;
        }
        if (matches.findById(matchId).isEmpty()) {
            session.close(CloseStatus.BAD_DATA.withReason("unknown match"));
            return;
        }

        // One wrapper per fan: sends on this session are serialized one at a time.
        WebSocketSession safe = new ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, BUFFER_LIMIT_BYTES);
        ClientConnection client = new ClientConnection(safe, since);
        session.getAttributes().put(MATCH_ID, matchId);
        session.getAttributes().put(CLIENT, client);

        // STEP 1: register first. From now on new balls are buffered for this fan.
        hub.register(matchId, client);
        log.info("ws connected session={} matchId={} since={} replay={} fans={}",
                session.getId(), matchId, since, wantsReplay, hub.size(matchId));
        safe.sendMessage(new TextMessage("{\"type\":\"hello\"}"));

        // STEP 2: replay every ball after `since`, in chunks (only if the client asked for it).
        if (wantsReplay) {
            long cursor = since;
            while (true) {
                List<Ball> chunk = balls.findSince(matchId, cursor, REPLAY_CHUNK);
                for (Ball b : chunk) {
                    client.deliverReplay(b.seq(), hub.toMessage(b));
                    cursor = b.seq();
                }
                if (chunk.size() < REPLAY_CHUNK) {
                    break;
                }
            }
        }

        // STEP 3: flush the buffer (skipping seq <= lastSent) and go live.
        client.goLive();
    }

    /** The browser answered our ping: this fan is alive. */
    @Override
    protected void handlePongMessage(WebSocketSession session, PongMessage message) {
        Object client = session.getAttributes().get(CLIENT);
        if (client != null) {
            ((ClientConnection) client).touch();
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Object matchId = session.getAttributes().get(MATCH_ID);
        Object client = session.getAttributes().get(CLIENT);
        if (matchId != null && client != null) {
            hub.unregister((String) matchId, (ClientConnection) client);
        }
        log.info("ws closed session={} status={}", session.getId(), status);
    }
}