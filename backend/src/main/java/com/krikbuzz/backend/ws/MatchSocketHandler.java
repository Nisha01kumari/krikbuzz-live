package com.krikbuzz.backend.ws;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class MatchSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(MatchSocketHandler.class);
    private static final String MATCH_ID = "matchId";

    private final MatchHub hub;

    // Spring passes the one shared MatchHub here (constructor injection).
    public MatchSocketHandler(MatchHub hub) {
        this.hub = hub;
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

        if (matchId == null || matchId.isBlank() || since < 0) {
            session.close(CloseStatus.BAD_DATA.withReason("matchId required, since must be a non-negative integer"));
            return;
        }

        // Remember which room this session is in, so we can remove it on close.
        session.getAttributes().put(MATCH_ID, matchId);
        hub.register(matchId, session);

        log.info("ws connected session={} matchId={} since={} fans={}",
                session.getId(), matchId, since, hub.size(matchId));
        session.sendMessage(new TextMessage("{\"type\":\"hello\"}"));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Object matchId = session.getAttributes().get(MATCH_ID);
        if (matchId != null) {
            hub.unregister((String) matchId, session);
        }
        log.info("ws closed session={} status={}", session.getId(), status);
    }
}