package com.krikbuzz.backend.prediction;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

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
}