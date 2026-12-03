package dev.myah.chat;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public final class EasterEggTest {
    @Test public void recognizesOnlyTheHiddenPhrase() {
        assertTrue(EasterEgg.matchesTrigger(" i still miss you "));
        assertFalse(EasterEgg.matchesTrigger("i still miss u"));
    }
}
