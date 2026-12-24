package com.krikbuzz.backend.match;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class MatchRepository {

    public record MatchInfo(String id, String teamA, String teamB, String status,
                            int currentCycle, int oversLimit) {}

    private static final RowMapper<MatchInfo> MAPPER = (rs, i) -> new MatchInfo(
            rs.getString("id"),
            rs.getString("team_a"),
            rs.getString("team_b"),
            rs.getString("status"),
            rs.getInt("current_cycle"),
            rs.getInt("overs_limit"));

    private final JdbcClient jdbc;

    public MatchRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<MatchInfo> findById(String id) {
        return jdbc.sql("""
                SELECT id, team_a, team_b, status, current_cycle, overs_limit
                FROM matches WHERE id = :id
                """)
                .param("id", id)
                .query(MAPPER)
                .optional();
    }

    public void updateCycle(String id, int cycle) {
        jdbc.sql("UPDATE matches SET current_cycle = :cycle WHERE id = :id")
                .param("cycle", cycle)
                .param("id", id)
                .update();
    }

    public List<MatchInfo> findAll() {
        return jdbc.sql("""
                SELECT id, team_a, team_b, status, current_cycle, overs_limit
                FROM matches ORDER BY id
                """)
                .query(MAPPER)
                .list();
    }
}