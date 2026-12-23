package com.krikbuzz.backend.match;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.krikbuzz.backend.match.BallGenerator.Outcome;

class BallGeneratorTest {

    private final BallGenerator gen = new BallGenerator(new Random(1));

    private void assertRuns(int roll, int expectedRuns) {
        Outcome o = gen.pick(roll, 0);
        assertEquals(expectedRuns, o.runs(), "roll " + roll);
        assertEquals("none", o.extraType(), "roll " + roll);
        assertEquals(0, o.extras(), "roll " + roll);
        assertTrue(o.isLegal(), "roll " + roll);
        assertFalse(o.wicket(), "roll " + roll);
    }

    @Test
    void dotBallBand() {
        assertRuns(0, 0);
        assertRuns(34, 0);
    }

    @Test
    void oneRunBand() {
        assertRuns(35, 1);
        assertRuns(64, 1);
    }

    @Test
    void twoThreeFourSixBands() {
        assertRuns(65, 2);
        assertRuns(72, 2);
        assertRuns(73, 3);
        assertRuns(74, 4);
        assertRuns(83, 4);
        assertRuns(84, 6);
        assertRuns(87, 6);
    }

    @Test
    void wicketBand() {
        for (int roll : new int[]{88, 92}) {
            Outcome o = gen.pick(roll, 0);
            assertTrue(o.wicket(), "roll " + roll);
            assertTrue(o.isLegal(), "roll " + roll);
            assertEquals(0, o.runs(), "roll " + roll);
            assertNotNull(o.wicketType(), "roll " + roll);
        }
    }

    @Test
    void wideIsNotLegalAndAddsOneExtra() {
        for (int roll : new int[]{93, 95}) {
            Outcome o = gen.pick(roll, 0);
            assertEquals("wide", o.extraType());
            assertEquals(1, o.extras());
            assertFalse(o.isLegal());
            assertFalse(o.wicket());
        }
    }

    @Test
    void noBallIsNotLegal() {
        Outcome o = gen.pick(96, 0);
        assertEquals("noball", o.extraType());
        assertEquals(1, o.extras());
        assertFalse(o.isLegal());
    }

    @Test
    void byeAndLegByeAreLegalWithOneExtraAndNoBatRuns() {
        Outcome bye = gen.pick(97, 0);
        assertEquals("bye", bye.extraType());
        assertEquals(0, bye.runs());
        assertEquals(1, bye.extras());
        assertTrue(bye.isLegal());

        for (int roll : new int[]{98, 99}) {
            Outcome lb = gen.pick(roll, 0);
            assertEquals("legbye", lb.extraType(), "roll " + roll);
            assertEquals(1, lb.extras(), "roll " + roll);
            assertTrue(lb.isLegal(), "roll " + roll);
        }
    }

    @Test
    void wicketPickChoosesTypeAndNeverCrashes() {
        assertEquals("bowled", gen.pick(90, 0).wicketType());
        assertEquals("caught", gen.pick(90, 1).wicketType());
        assertEquals("lbw", gen.pick(90, 2).wicketType());
        assertEquals("runout", gen.pick(90, 3).wicketType());
        assertEquals("bowled", gen.pick(90, 4).wicketType());   // ghoom ke wapas
        assertNotNull(gen.pick(90, -1).wicketType());            // negative bhi chalega
    }

    @Test
    void allHundredRollsMatchTheWeights() {
        Map<String, Integer> count = new HashMap<>();
        for (int roll = 0; roll < 100; roll++) {
            Outcome o = gen.pick(roll, 0);
            String key = o.extraType() + "/" + o.runs() + "/" + o.wicket();
            count.merge(key, 1, Integer::sum);
        }
        assertEquals(35, count.get("none/0/false"));
        assertEquals(30, count.get("none/1/false"));
        assertEquals(8, count.get("none/2/false"));
        assertEquals(1, count.get("none/3/false"));
        assertEquals(10, count.get("none/4/false"));
        assertEquals(4, count.get("none/6/false"));
        assertEquals(5, count.get("none/0/true"));
        assertEquals(3, count.get("wide/0/false"));
        assertEquals(1, count.get("noball/0/false"));
        assertEquals(1, count.get("bye/0/false"));
        assertEquals(2, count.get("legbye/0/false"));
    }

    @Test
    void nextAlwaysGivesAValidOutcome() {
        for (int i = 0; i < 10_000; i++) {
            Outcome o = gen.next();
            assertNotNull(o.extraType());
            if (!o.isLegal()) {
                assertTrue(o.extraType().equals("wide") || o.extraType().equals("noball"));
            }
            if (o.wicket()) {
                assertNotNull(o.wicketType());
            }
        }
    }
}