package com.krikbuzz.backend.ws;

import com.krikbuzz.backend.match.Ball;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.ObjectMapper;

@Component
public class MatchHub {

    private static final Logger log = LoggerFactory.getLogger(MatchHub.class);

    private final ObjectMapper mapper;

    // matchId -> all fans connected to that match (one "channel" per match)
    private final Map<String, Set<WebSocketSession>> rooms = new ConcurrentHashMap<>();

    public MatchHub(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public void register(String matchId, WebSocketSession session) {
        rooms.computeIfAbsent(matchId, id -> ConcurrentHashMap.newKeySet()).add(session);
    }

    public void unregister(String matchId, WebSocketSession session) {
        Set<WebSocketSession> room = rooms.get(matchId);
        if (room != null) {
            room.remove(session);
        }
    }

    public int size(String matchId) {
        Set<WebSocketSession> room = rooms.get(matchId);
        return room == null ? 0 : room.size();
    }

    public void broadcast(Ball ball) {
        Set<WebSocketSession> room = rooms.get(ball.matchId());
        if (room == null || room.isEmpty()) {
            return;
        }
        // Serialize ONCE, then send the same message to every fan.
        TextMessage message = new TextMessage(
                mapper.writeValueAsString(Map.of("type", "ball", "ball", ball)));

        for (WebSocketSession session : room) {
            try {
                if (session.isOpen()) {
                    session.sendMessage(message);
                }
            } catch (IOException e) {
                log.warn("send failed, dropping session={}", session.getId());
                room.remove(session);
            }
        }
    }
}