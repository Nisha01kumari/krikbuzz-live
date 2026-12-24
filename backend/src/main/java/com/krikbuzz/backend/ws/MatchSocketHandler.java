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

        log.info("ws connected session={} matchId={} since={}", session.getId(), matchId, since);
        session.sendMessage(new TextMessage("{\"type\":\"hello\"}"));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        log.info("ws closed session={} status={}", session.getId(), status);
    }
}