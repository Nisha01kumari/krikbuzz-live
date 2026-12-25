package com.krikbuzz.backend.chat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LocalModeratorTest {

    private final LocalModerator moderator = new LocalModerator();

    @Test
    void blocksABlockedWordWhateverTheCaseOrPunctuation() {
        assertTrue(moderator.isBlocked("you are a bitch"));
        assertTrue(moderator.isBlocked("SHIT!!!"));
    }

    @Test
    void blocksDigitAndSymbolTricks() {
        assertTrue(moderator.isBlocked("sh1t"));
        assertTrue(moderator.isBlocked("b1tch"));
        assertTrue(moderator.isBlocked("@sshole"));
    }

    @Test
    void blocksALongWordSpelledWithSpaces() {
        assertTrue(moderator.isBlocked("m a d a r c h o d"));
    }

    @Test
    void doesNotBlockNormalCricketTalk() {
        assertFalse(moderator.isBlocked("What a mishit, still it went for six!"));
        assertFalse(moderator.isBlocked("Kohli is brilliant, great over"));
        assertFalse(moderator.isBlocked("India needs 100 runs"));
    }

    @Test
    void emptyOrMissingTextIsNotBlocked() {
        assertFalse(moderator.isBlocked(null));
        assertFalse(moderator.isBlocked("   "));
    }
}