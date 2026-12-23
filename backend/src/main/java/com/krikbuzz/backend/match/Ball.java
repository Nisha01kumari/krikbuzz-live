package com.krikbuzz.backend.match;

/**
 * One delivery. "runs" is off the bat; "extras" is separate (wide/no-ball penalty, byes, leg-byes).
 * Total runs for the delivery = runs + extras. A no-ball six is runs=6, extras=1.
 */
public record Ball(
        String matchId,
        long seq,
        int innings,
        int over,
        int ballInOver,
        String batter,
        String bowler,
        int runs,
        String extraType,   // "none", "wide", "noball", "bye" or "legbye"
        int extras,
        boolean isLegal,    // false for wide and no-ball
        boolean wicket,
        String wicketType,  // null when there is no wicket
        long ts) {
}