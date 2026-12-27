package com.krikbuzz.backend.ai;

import com.krikbuzz.backend.match.Ball;

/** Builds the facts we give the AI, and the plain-text fallback line used when the AI cannot answer. */
public final class CommentaryText {

    private CommentaryText() {
    }

    /**
     * The only information the model may use. It describes THIS ball only: no team total, no wickets
     * fallen. Less data means fewer things the model can get wrong. Every number in the model's answer
     * must appear here, and the validator also checks claims (wicket, extra, boundary) against it.
     */
    public static String facts(Ball b) {
        String type = b.extraType() == null ? "none" : b.extraType();
        String extra = "none".equals(type) ? "none" : type + " " + b.extras();
        String wicket = b.wicket()
                ? "yes (" + (b.wicketType() == null ? "unknown" : b.wicketType()) + ")"
                : "no";
        return "over: " + (b.over() + 1)                       // DB over is 0-based
                + "; batter: " + b.batter()
                + "; bowler: " + b.bowler()
                + "; runs off the bat: " + b.runs()
                + "; extra: " + extra
                + "; wicket: " + wicket;
    }

  

    /** A deterministic line built only from the ball itself. Always available, never fails. */
    public static String template(Ball b) {
        if (b.wicket()) {
            return wicketLine(b);
        }
        String type = b.extraType() == null ? "none" : b.extraType();
        return switch (type) {
            case "wide" -> b.bowler() + " strays wide, an extra for the batting side.";
            case "noball" -> "No-ball! " + b.bowler() + " oversteps."
                    + (b.runs() > 0 ? " " + b.batter() + " makes it count with " + b.runs() + " off the bat." : "");
            case "bye" -> "Byes! The ball beats everyone and they scramble " + b.extras() + ".";
            case "legbye" -> "Leg byes! Off the pads, " + b.extras() + " added to the total.";
            default -> runsLine(b);
        };
    }

    private static String wicketLine(Ball b) {
        String kind = b.wicketType() == null ? "" : b.wicketType().toLowerCase().replaceAll("[^a-z]", "");
        if (kind.equals("runout")) {
            return "OUT! " + b.batter() + " is run out!";          // not credited to the bowler
        }
        String how = b.wicketType() == null ? "out" : b.wicketType();
        return "WICKET! " + b.bowler() + " gets " + b.batter() + " (" + how + ").";
    }

    private static String runsLine(Ball b) {
        return switch (b.runs()) {
            case 0 -> "Dot ball. " + b.bowler() + " keeps " + b.batter() + " quiet.";
            case 1 -> b.batter() + " takes a single off " + b.bowler() + ".";
            case 2 -> "Two runs, good running by " + b.batter() + ".";
            case 3 -> "Three runs! " + b.batter() + " pushes hard.";
            case 4 -> "FOUR! " + b.batter() + " finds the boundary off " + b.bowler() + ".";
            case 6 -> "SIX! " + b.batter() + " sends " + b.bowler() + " into the stands!";
            default -> b.batter() + " scores " + b.runs() + " off " + b.bowler() + ".";
        };
    }
}