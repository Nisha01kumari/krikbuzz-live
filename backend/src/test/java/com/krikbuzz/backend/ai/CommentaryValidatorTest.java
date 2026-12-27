package com.krikbuzz.backend.ai;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CommentaryValidatorTest {

    // Same shape as CommentaryText.facts(): this ball only, no team total.
    private static final String FACTS =
            "over: 5; batter: Kohli; bowler: Starc; runs off the bat: 6; extra: none; wicket: no";

    @Test
    void acceptsALineThatOnlyUsesGivenNumbers() {
        assertTrue(CommentaryValidator.isAcceptable("SIX! Kohli launches it for 6 runs in over 5.", FACTS));
    }

    @Test
    void acceptsALineWithNoNumbers() {
        assertTrue(CommentaryValidator.isAcceptable("What a hit by Kohli!", FACTS));
    }

    @Test
    void rejectsAnInventedNumber() {
        assertFalse(CommentaryValidator.isAcceptable("Kohli hits a six, now on 52!", FACTS));
    }

    @Test
    void rejectsAnInventedNumberWord() {
        assertFalse(CommentaryValidator.isAcceptable("Kohli reaches his fifty with a six!", FACTS));
    }

    @Test
    void rejectsScoreLikeTextEvenIfTheDigitsAreInTheFacts() {
        assertFalse(CommentaryValidator.isAcceptable("Kohli hits a six, making it 6/5.", FACTS));
        assertFalse(CommentaryValidator.isAcceptable("Kohli hits a six, making it 6 for 5.", FACTS));
    }

    @Test
    void rejectsNullAndEmpty() {
        assertFalse(CommentaryValidator.isAcceptable(null, FACTS));
        assertFalse(CommentaryValidator.isAcceptable("   ", FACTS));
    }

    @Test
    void rejectsMoreThan25Words() {
        assertTrue(CommentaryValidator.isAcceptable("a ".repeat(25).trim(), FACTS));
        assertFalse(CommentaryValidator.isAcceptable("a ".repeat(26).trim(), FACTS));
    }

    @Test
    void rejectsMoreThanOneLine() {
        assertFalse(CommentaryValidator.isAcceptable("First line\nSecond line", FACTS));
    }
}