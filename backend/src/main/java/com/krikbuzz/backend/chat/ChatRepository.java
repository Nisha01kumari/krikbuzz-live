package com.krikbuzz.backend.chat;

import java.util.List;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class ChatRepository {

    private static final RowMapper<ChatMessage> MAPPER = (rs, i) -> new ChatMessage(
            rs.getLong("id"),
            rs.getString("match_id"),
            rs.getLong("user_id"),
            rs.getString("name"),
            rs.getString("text"),
            rs.getTimestamp("created_at").getTime());

    private final JdbcClient jdbc;

    public ChatRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Saves a message and returns it as stored (with its id, the fan's name and the time). */
    public ChatMessage insert(String matchId, long userId, String text) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO chat_messages (match_id, user_id, text) VALUES (:matchId, :userId, :text)")
                .param("matchId", matchId)
                .param("userId", userId)
                .param("text", text)
                .update(keys);
        long id = keys.getKey().longValue();
        return jdbc.sql("""
                SELECT c.id, c.match_id, c.user_id, u.name, c.text, c.created_at
                FROM chat_messages c JOIN users u ON u.id = c.user_id
                WHERE c.id = :id
                """)
                .param("id", id)
                .query(MAPPER)
                .single();
    }

    /** The latest messages of a match, oldest first (so the screen can show them top to bottom). */
    public List<ChatMessage> findLatest(String matchId, int limit) {
        return jdbc.sql("""
                SELECT * FROM (
                    SELECT c.id, c.match_id, c.user_id, u.name, c.text, c.created_at
                    FROM chat_messages c JOIN users u ON u.id = c.user_id
                    WHERE c.match_id = :matchId
                    ORDER BY c.created_at DESC, c.id DESC
                    LIMIT :limit
                ) latest
                ORDER BY created_at ASC, id ASC
                """)
                .param("matchId", matchId)
                .param("limit", limit)
                .query(MAPPER)
                .list();
    }
}