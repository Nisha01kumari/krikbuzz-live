package com.krikbuzz.backend.ws;

import com.krikbuzz.backend.match.Ball;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import tools.jackson.databind.ObjectMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.socket.CloseStatus;
import java.util.LinkedHashMap;

@Component
public class MatchHub {

    private static final Logger log = LoggerFactory.getLogger(MatchHub.class);
    static final long HEARTBEAT_INTERVAL_MS = 25_000;
    static final long HEARTBEAT_TIMEOUT_MS = 60_000;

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
        /** One JSON format for replayed and live balls. Flat, as the contract says. */
    public TextMessage toMessage(Ball ball) {
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("type", "ball");
        msg.put("matchId", ball.matchId());
        msg.put("seq", ball.seq());
        msg.put("innings", ball.innings());
        msg.put("over", ball.over());
        msg.put("ballInOver", ball.ballInOver());
        msg.put("batter", ball.batter());
        msg.put("bowler", ball.bowler());
        msg.put("runs", ball.runs());
        msg.put("extraType", ball.extraType());
        msg.put("extras", ball.extras());
        msg.put("isLegal", ball.isLegal());
        msg.put("wicket", ball.wicket());
        msg.put("wicketType", ball.wicketType());
        msg.put("ts", ball.ts());
        return new TextMessage(mapper.writeValueAsString(msg));
    }
    public void broadcast(Ball ball) {
        Set<ClientConnection> room = rooms.get(ball.matchId());
        if (room == null || room.isEmpty()) {
            return;
        }
        TextMessage message = toMessage(ball);
              // serialize ONCE
        for (ClientConnection client : room) {
            if (client.isClosed()) {
                room.remove(client);
                continue;
            }
            client.deliverLive(ball.seq(), message);     // never blocks on the network
        }
    }
    
    /**
     * Sends a message that is not a ball (leaderboard, chat, ...) to every live fan of a match.
     * The JSON is flat: "type" first, then the extra fields.
     */
    public void broadcastEvent(String matchId, String type, Map<String, Object> data) {
        Set<ClientConnection> room = rooms.get(matchId);
        if (room == null || room.isEmpty()) {
            return;
        }
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("type", type);
        msg.putAll(data);
        TextMessage message = new TextMessage(mapper.writeValueAsString(msg));   // serialize ONCE
        for (ClientConnection client : room) {
            if (client.isClosed()) {
                room.remove(client);
                continue;
            }
            client.deliverEvent(message);                 // never blocks on the network
        }
    }
    @Scheduled(initialDelay = HEARTBEAT_INTERVAL_MS, fixedDelay = HEARTBEAT_INTERVAL_MS)
    void heartbeat() {
        checkConnections(System.currentTimeMillis());
    }

    /** Separate method with a time argument, so a test can pretend that time has passed. */
    void checkConnections(long nowMillis) {
        for (Set<ClientConnection> room : rooms.values()) {
            for (ClientConnection client : room) {
                if (client.isClosed()) {
                    room.remove(client);
                    continue;
                }
                if (nowMillis - client.lastSeen() > HEARTBEAT_TIMEOUT_MS) {
                    log.info("no heartbeat, dropping session={}", client.session().getId());
                    client.close(CloseStatus.SESSION_NOT_RELIABLE.withReason("no heartbeat"));
                    room.remove(client);
                    continue;
                }
                client.ping();
            }
        }
    }
}