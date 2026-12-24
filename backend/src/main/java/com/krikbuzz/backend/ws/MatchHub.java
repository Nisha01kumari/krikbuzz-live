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
import tools.jackson.databind.ObjectMapper;

@Component
public class MatchHub {

    private static final Logger log = LoggerFactory.getLogger(MatchHub.class);

    private final ObjectMapper mapper;

    // matchId -> every fan connected to that match
    private final Map<String, Set<ClientConnection>> rooms = new ConcurrentHashMap<>();

    public MatchHub(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    void register(String matchId, ClientConnection client) {
        rooms.computeIfAbsent(matchId, id -> ConcurrentHashMap.newKeySet()).add(client);
    }

    void unregister(String matchId, ClientConnection client) {
        Set<ClientConnection> room = rooms.get(matchId);
        if (room != null) {
            room.remove(client);
        }
    }

    public int size(String matchId) {
        Set<ClientConnection> room = rooms.get(matchId);
        return room == null ? 0 : room.size();
    }

    /** One JSON format for both replayed and live balls. */
    public TextMessage toMessage(Ball ball) {
        return new TextMessage(mapper.writeValueAsString(Map.of("type", "ball", "ball", ball)));
    }

    public void broadcast(Ball ball) {
        Set<ClientConnection> room = rooms.get(ball.matchId());
        if (room == null || room.isEmpty()) {
            return;
        }
        TextMessage message = toMessage(ball);      // serialize ONCE

        for (ClientConnection client : room) {
            try {
                client.deliverLive(ball.seq(), message);
            } catch (IOException e) {
                log.warn("send failed, dropping session={}", client.session().getId());
                room.remove(client);
            }
        }
    }
}