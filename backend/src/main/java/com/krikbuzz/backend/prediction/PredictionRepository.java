package com.krikbuzz.backend.prediction;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public class PredictionRepository {

    private final JdbcClient jdbc;

    public PredictionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Saves one prediction.
     * Throws DuplicateKeyException if this fan already predicted this over:
     * the UNIQUE constraint uq_pred_one_per_over is the final guard.
     */
    public void insert(String matchId, int cycle, long userId, int innings, int over, String bucket) {
        jdbc.sql("""
                INSERT INTO predictions (match_id, cycle, user_id, innings, over_no, bucket)
                VALUES (:matchId, :cycle, :userId, :innings, :over, :bucket)
                """)
                .param("matchId", matchId)
                .param("cycle", cycle)
                .param("userId", userId)
                .param("innings", innings)
                .param("over", over)
                .param("bucket", bucket)
                .update();
    }
    
    /** One over that has finished but still has unscored predictions. */
    public record FinishedOver(int innings, int over) {
    }

    /**
     * Overs with unscored predictions that are finished: 6 legal balls exist,
     * or a later ball (next over / next innings) exists. Safe to call after every ball.
     */
    public List<FinishedOver> findFinishedUnscoredOvers(String matchId, int cycle) {
        return jdbc.sql("""
                SELECT DISTINCT p.innings, p.over_no
                FROM predictions p
                WHERE p.match_id = :matchId AND p.cycle = :cycle AND p.scored = FALSE
                  AND (
                    (SELECT COUNT(*) FROM balls b
                      WHERE b.match_id = p.match_id AND b.cycle = p.cycle
                        AND b.innings = p.innings AND b.over_no = p.over_no
                        AND b.is_legal = TRUE) >= 6
                    OR EXISTS (SELECT 1 FROM balls b
                      WHERE b.match_id = p.match_id AND b.cycle = p.cycle
                        AND (b.innings > p.innings
                             OR (b.innings = p.innings AND b.over_no > p.over_no)))
                  )
                """)
                .param("matchId", matchId)
                .param("cycle", cycle)
                .query((rs, i) -> new FinishedOver(rs.getInt("innings"), rs.getInt("over_no")))
                .list();
    }

    /** Gives points to every still-unscored prediction of this bucket for this over. */
    public int markScored(String matchId, int cycle, int innings, int over, String bucket, int points) {
        return jdbc.sql("""
                UPDATE predictions SET scored = TRUE, points = :points
                WHERE match_id = :matchId AND cycle = :cycle AND innings = :innings
                  AND over_no = :over AND bucket = :bucket AND scored = FALSE
                """)
                .param("points", points)
                .param("matchId", matchId)
                .param("cycle", cycle)
                .param("innings", innings)
                .param("over", over)
                .param("bucket", bucket)
                .update();
    }
    
    /** One line of the leaderboard, without the rank. */
    public record ScoreRow(long userId, String name, long points) {
    }

    /** Total points per fan for one match (all cycles), best first. Ties are ordered by name. */
    public List<ScoreRow> leaderboard(String matchId, int limit) {
        return jdbc.sql("""
                SELECT u.id AS user_id, u.name AS name, SUM(p.points) AS total
                FROM predictions p
                JOIN users u ON u.id = p.user_id
                WHERE p.match_id = :matchId AND p.scored = TRUE
                GROUP BY u.id, u.name
                ORDER BY total DESC, u.name ASC, u.id ASC
                LIMIT :limit
                """)
                .param("matchId", matchId)
                .param("limit", limit)
                .query((rs, i) -> new ScoreRow(rs.getLong("user_id"), rs.getString("name"), rs.getLong("total")))
                .list();
    }
}