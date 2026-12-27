package com.krikbuzz.backend.ai;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.krikbuzz.backend.match.Ball;

class CommentaryTextTest {

    private static Ball ball(int runs, String extraType, int extras, boolean legal,
                             boolean wicket, String wicketType) {
        return new Ball("demo", 7L, 1, 4, 1, "Kohli", "Starc",
                runs, extraType, extras, legal, wicket, wicketType, 0L);
    }

    private static Ball runsBall(int runs) {
        return ball(runs, "none", 0, true, false, null);
    }

    @Test
    void sixAndFourNameTheBatterAndBowler() {
        String six = CommentaryText.template(runsBall(6));
        assertTrue(six.contains("SIX") && six.contains("Kohli") && six.contains("Starc"));
        assertTrue(CommentaryText.template(runsBall(4)).contains("FOUR"));
    }

    @Test
    void dotBallAndSingle() {
        assertTrue(CommentaryText.template(runsBall(0)).contains("Dot ball"));
        assertTrue(CommentaryText.template(runsBall(1)).contains("single"));
    }

    @Test
    void wicketNamesHowHeWasOut() {
        String line = CommentaryText.template(ball(0, "none", 0, true, true, "bowled"));
        assertTrue(line.contains("WICKET") && line.contains("Kohli") && line.contains("bowled"));
    }

    @Test
    void runOutIsNotCreditedToTheBowler() {
        String line = CommentaryText.template(ball(0, "none", 0, true, true, "run out"));
        assertTrue(line.contains("run out"));
        assertFalse(line.contains("Starc"));
    }

    @Test
    void wicketWithoutATypeStillWorks() {
        assertTrue(CommentaryText.template(ball(0, "none", 0, true, true, null)).contains("WICKET"));
    }

    @Test
    void extrasHaveTheirOwnLines() {
        assertTrue(CommentaryText.template(ball(0, "wide", 1, false, false, null)).contains("wide"));
        assertTrue(CommentaryText.template(ball(0, "noball", 1, false, false, null)).contains("No-ball"));
        assertTrue(CommentaryText.template(ball(6, "noball", 1, false, false, null)).contains("6 off the bat"));
        assertTrue(CommentaryText.template(ball(0, "bye", 2, true, false, null)).contains("Byes"));
        assertTrue(CommentaryText.template(ball(0, "legbye", 1, true, false, null)).contains("Leg byes"));
    }

    @Test
    void factsShowOverAsOneBasedAndHaveNoTeamScore() {
        String facts = CommentaryText.facts(runsBall(6));
        assertTrue(facts.contains("over: 5"));            // DB over 4 is the 5th over
        assertTrue(facts.contains("runs off the bat: 6"));
        assertFalse(facts.contains("score"));
    }

    @Test
    void aGoodLineBuiltFromTheFactsPassesTheValidator() {
        String facts = CommentaryText.facts(runsBall(6));
        assertTrue(CommentaryValidator.isAcceptable("SIX! Kohli smashes Starc over the rope.", facts));
        assertFalse(CommentaryValidator.isAcceptable("SIX! Kohli smashes it, 52 now.", facts));
        assertFalse(CommentaryValidator.isAcceptable("SIX! Kohli smashes it, 38/1 now.", facts));
    }
}
