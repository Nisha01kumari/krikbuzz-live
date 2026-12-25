package com.krikbuzz.backend.match;

import java.sql.Types;
import java.util.List;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class BallRepository {

    private final JdbcClient jdbc;

    public BallRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<Ball> BALL_MAPPER = (rs, i) -> new Ball(
            rs.getString("match_id"),
            rs.getLong("seq"),
            rs.getInt("innings"),
            rs.getInt("over_no"),
            rs.getInt("ball_in_over"),
            rs.getString("batter"),
            rs.getString("bowler"),
            rs.getInt("runs"),
            rs.getString("extra_type"),
            rs.getInt("extras"),
            rs.getBoolean("is_legal"),
            rs.getBoolean("wicket"),
            rs.getString("wicket_type"),
            rs.getLong("ts"));

    /** Next seq for this match. Never resets, so it is MAX + 1 (not a counter in memory). */
    public long nextSeq(String matchId) {
        return jdbc.sql("SELECT COALESCE(MAX(seq), 0) + 1 FROM balls WHERE match_id = :matchId")
                .param("matchId", matchId)
                .query(Long.class)
                .single();
    }

    /** Throws DuplicateKeyException if (match_id, seq) already exists: UNIQUE is the last line of defence. */
    public void insert(Ball b, int cycle) {
        jdbc.sql("""
                INSERT INTO balls (match_id, seq, cycle, innings, over_no, ball_in_over,
                                   batter, bowler, runs, extra_type, extras,
                                   is_legal, wicket, wicket_type, ts)
                VALUES (:matchId, :seq, :cycle, :innings, :over, :ballInOver,
                        :batter, :bowler, :runs, :extraType, :extras,
                        :isLegal, :wicket, :wicketType, :ts)
                """)
                .param("matchId", b.matchId())
                .param("seq", b.seq())
                .param("cycle", cycle)
                .param("innings", b.innings())
                .param("over", b.over())
                .param("ballInOver", b.ballInOver())
                .param("batter", b.batter())
                .param("bowler", b.bowler())
                .param("runs", b.runs())
                .param("extraType", b.extraType())
                .param("extras", b.extras())
                .param("isLegal", b.isLegal())
                .param("wicket", b.wicket())
                .param("wicketType", b.wicketType(), Types.VARCHAR)
                .param("ts", b.ts())
                .update();
    }

    /** All balls of one cycle, oldest first. */
    public List<Ball> findByCycle(String matchId, int cycle) {
        return jdbc.sql("""
                SELECT match_id, seq, innings, over_no, ball_in_over, batter, bowler,
                       runs, extra_type, extras, is_legal, wicket, wicket_type, ts
                FROM balls
                WHERE match_id = :matchId AND cycle = :cycle
                ORDER BY seq
                """)
                .param("matchId", matchId)
                .param("cycle", cycle)
                .query(BALL_MAPPER)
                .list();
    }
    public List<Ball> findSince(String matchId, long since, int limit) {
        return jdbc.sql("""
                SELECT match_id, seq, innings, over_no, ball_in_over, batter, bowler,
                       runs, extra_type, extras, is_legal, wicket, wicket_type, ts
                FROM balls
                WHERE match_id = :matchId AND seq > :since
                ORDER BY seq
                LIMIT :limit
                """)
                .param("matchId", matchId)
                .param("since", since)
                .param("limit", limit)
                .query(BALL_MAPPER)
                .list();
    }
    
    /**
     * True once the first legal ball of this over exists in this cycle.
     * That is the moment predictions for the over are locked.
     * (over is 0-based, same as the ball JSON.)
     */
    public boolean hasLegalBall(String matchId, int cycle, int innings, int over) {
        Integer count = jdbc.sql("""
                SELECT COUNT(*) FROM balls
                WHERE match_id = :matchId AND cycle = :cycle
                  AND innings = :innings AND over_no = :over
                  AND is_legal = TRUE
                """)
                .param("matchId", matchId)
                .param("cycle", cycle)
                .param("innings", innings)
                .param("over", over)
                .query(Integer.class)
                .single();
        return count > 0;
    }
    
    /** Total runs of one over: runs off the bat plus extras. */
    public int overRuns(String matchId, int cycle, int innings, int over) {
        return jdbc.sql("""
                SELECT COALESCE(SUM(runs + extras), 0) FROM balls
                WHERE match_id = :matchId AND cycle = :cycle
                  AND innings = :innings AND over_no = :over
                """)
                .param("matchId", matchId)
                .param("cycle", cycle)
                .param("innings", innings)
                .param("over", over)
                .query(Integer.class)
                .single();
    }
}