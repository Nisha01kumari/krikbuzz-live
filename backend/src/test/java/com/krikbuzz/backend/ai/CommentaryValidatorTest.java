package com.krikbuzz.backend.ai;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CommentaryValidatorTest {

    private static final String FACTS = "over 4.2, runs 6, score 38/1";

    @Test
    void acceptsALineThatOnlyUsesGivenNumbers() {
        assertTrue(CommentaryValidator.isAcceptable("SIX! Kohli launches it, 38/1 after 4.2 overs.", FACTS));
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