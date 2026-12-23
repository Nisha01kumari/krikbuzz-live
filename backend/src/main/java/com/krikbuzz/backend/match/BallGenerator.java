package com.krikbuzz.backend.match;

import java.util.Random;

import org.springframework.stereotype.Component;

@Component
public class BallGenerator {

    /** Ek delivery ka natija (abhi tak batter/bowler/seq nahi judte). */
    public record Outcome(int runs, String extraType, int extras,
                          boolean isLegal, boolean wicket, String wicketType) {}

    private static final String[] WICKET_TYPES = {"bowled", "caught", "lbw", "runout"};

    private final Random random;

    public BallGenerator() {
        this(new Random());
    }

    // Test ke liye: apna Random de sakte hain
    public BallGenerator(Random random) {
        this.random = random;
    }

    public Outcome next() {
        return pick(random.nextInt(100), random.nextInt(WICKET_TYPES.length));
    }

    /** roll: 0..99, wicketPick: kaun-sa out hone ka tareeka (sirf wicket par kaam aata hai). */
    public Outcome pick(int roll, int wicketPick) {
        if (roll < 35) return runs(0);                       // 35%  dot
        if (roll < 65) return runs(1);                       // 30%  one
        if (roll < 73) return runs(2);                       //  8%  two
        if (roll < 74) return runs(3);                       //  1%  three
        if (roll < 84) return runs(4);                       // 10%  four
        if (roll < 88) return runs(6);                       //  4%  six
        if (roll < 93) {                                     //  5%  wicket
            return new Outcome(0, "none", 0, true, true,
                    WICKET_TYPES[Math.floorMod(wicketPick, WICKET_TYPES.length)]);
        }
        if (roll < 96) return new Outcome(0, "wide", 1, false, false, null);    // 3%
        if (roll < 97) return new Outcome(0, "noball", 1, false, false, null);  // 1%
        if (roll < 98) return new Outcome(0, "bye", 1, true, false, null);      // 1%
        return new Outcome(0, "legbye", 1, true, false, null);                  // 2%
    }

    private static Outcome runs(int r) {
        return new Outcome(r, "none", 0, true, false, null);
    }
}