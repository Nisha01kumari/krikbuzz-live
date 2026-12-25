package com.krikbuzz.backend.prediction;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ScoringRulesTest {

    @Test
    void runsFallIntoTheRightBucket() {
        assertEquals("0-5", ScoringRules.bucketOf(0));
        assertEquals("0-5", ScoringRules.bucketOf(5));
        assertEquals("6-10", ScoringRules.bucketOf(6));
        assertEquals("6-10", ScoringRules.bucketOf(10));
        assertEquals("11+", ScoringRules.bucketOf(11));
        assertEquals("11+", ScoringRules.bucketOf(36));
    }

    @Test
    void exactBucketGetsTen() {
        assertEquals(10, ScoringRules.points("0-5", "0-5"));
        assertEquals(10, ScoringRules.points("6-10", "6-10"));
        assertEquals(10, ScoringRules.points("11+", "11+"));
    }

    @Test
    void neighbouringBucketGetsThree() {
        assertEquals(3, ScoringRules.points("6-10", "11+"));
        assertEquals(3, ScoringRules.points("0-5", "6-10"));
        assertEquals(3, ScoringRules.points("11+", "6-10"));
    }

    @Test
    void farBucketGetsZero() {
        assertEquals(0, ScoringRules.points("0-5", "11+"));
        assertEquals(0, ScoringRules.points("11+", "0-5"));
    }

    @Test
    void unknownBucketGetsZero() {
        assertEquals(0, ScoringRules.points("abc", "0-5"));
    }
}