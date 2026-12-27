package com.krikbuzz.backend.ai;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.krikbuzz.backend.match.Ball;
import org.junit.jupiter.api.Test;

class CommentaryGroundingTest {

    private static Ball ball(int runs, String extraType, int extras, boolean wicket, String wicketType) {
        return new Ball("demo", 5L, 1, 0, 5, "Aarav", "Liam", runs, extraType, extras, true, wicket, wicketType, 1000L);
    }

    @Test
    void factsDescribeOnlyThisBall() {
        String facts = CommentaryText.facts(ball(1, "none", 0, false, null));
        assertFalse(facts.contains("score"), "no team score in the facts");
        assertFalse(facts.contains("/"), "no 8/1 style total in the facts");
        assertTrue(facts.contains("extra: none"));
        assertTrue(facts.contains("wicket: no"));
    }

    @Test
    void rejectsAScoreEvenWhenItsDigitsAreInTheFacts() {
        String facts = CommentaryText.facts(ball(1, "none", 0, false, null));
        assertFalse(CommentaryValidator.isAcceptable("Aarav takes a single, making it 1 for 1.", facts));
        assertFalse(CommentaryValidator.isAcceptable("Aarav takes a single, 1/1 now.", facts));
    }

    @Test
    void rejectsAWicketClaimWhenThereWasNoWicket() {
        String facts = CommentaryText.facts(ball(1, "none", 0, false, null));
        assertFalse(CommentaryValidator.isAcceptable("Aarav takes a single and no wickets fall.", facts));
    }

    @Test
    void rejectsAnExtrasClaimWhenThereWereNoExtras() {
        String facts = CommentaryText.facts(ball(1, "none", 0, false, null));
        assertFalse(CommentaryValidator.isAcceptable("A single with no extras.", facts));
    }

    @Test
    void rejectsABoundaryClaimOnASingle() {
        String facts = CommentaryText.facts(ball(1, "none", 0, false, null));
        assertFalse(CommentaryValidator.isAcceptable("Aarav finds the boundary off Liam.", facts));
    }

    @Test
    void acceptsALineThatMatchesTheFacts() {
        String facts = CommentaryText.facts(ball(1, "none", 0, false, null));
        assertTrue(CommentaryValidator.isAcceptable("Aarav takes a single off Liam.", facts));
    }

    @Test
    void acceptsWicketAndBoundaryWordsWhenTheyAreTrue() {
        String wicketFacts = CommentaryText.facts(ball(0, "none", 0, true, "bowled"));
        assertTrue(CommentaryValidator.isAcceptable("WICKET! Liam bowls Aarav.", wicketFacts));
        String sixFacts = CommentaryText.facts(ball(6, "none", 0, false, null));
        assertTrue(CommentaryValidator.isAcceptable("SIX! Aarav sends Liam into the stands.", sixFacts));
    }
}