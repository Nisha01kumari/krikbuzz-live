package com.krikbuzz.backend.chat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LocalModeratorDisguiseTest {

    private final LocalModerator moderator = new LocalModerator();

    @Test
    void blocksPlainAndDisguisedInsults() {
        String[] bad = {
            "fuck you", "FUCK", "f u c k you", "I f u c k you", "f.u.c.k", "f*ck", "sh*t",
            "fuuuck", "shiiit", "sh1t", "a$$hole", "b1tch", "madarchod", "m a d a r c h o d"
        };
        for (String text : bad) {
            assertTrue(moderator.isBlocked(text), "should block: " + text);
        }
    }

    @Test
    void allowsNormalCricketTalk() {
        String[] fine = {
            "great mishit by the batter", "what a shot", "pass it to him", "this hit is six",
            "Scunthorpe", "assist", "classic over", "4 runs", "1st innings", "wow!",
            "@Aarav nice one", "I am a fan"
        };
        for (String text : fine) {
            assertFalse(moderator.isBlocked(text), "should allow: " + text);
        }
    }

    @Test
    void emptyTextIsNotBlocked() {
        assertFalse(moderator.isBlocked(null));
        assertFalse(moderator.isBlocked("   "));
    }
}