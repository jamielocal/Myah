package dev.myah.chat;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Grim's ChatC ("Moving while chatting") flags a chat packet that arrives while the server still
 * believes the client is sprinting or sneaking. On a 1.8.9 client those are the only two states it
 * can see, so that is exactly what the local gate has to wait for.
 */
public class LocalChatQueueTest {
    @Test public void deliversWhenThePlayerIsStationary() {
        assertNull(LocalChatQueue.blockingState(false, false));
        assertNull(LocalChatQueue.blockingState(false, false));
    }

    @Test public void holdsWhileSprinting() {
        assertEquals("sprinting", LocalChatQueue.blockingState(true, false));
    }

    @Test public void holdsWhileSneaking() {
        assertEquals("sneaking", LocalChatQueue.blockingState(false, true));
    }

    @Test public void reportsSprintingFirstWhenBothAreSet() {
        assertEquals("sprinting", LocalChatQueue.blockingState(true, true));
    }

    /**
     * Held movement keys must not block delivery: Grim's input branch is gated on a 1.21.2+ client
     * which sends input state in a packet, and 1.8.9 never does. Blocking on keys alone would stall
     * every autoGG and bed alert for as long as the player walked.
     */
    @Test public void walkingWithNoSprintOrSneakIsNotBlocked() {
        assertNull(LocalChatQueue.blockingState(false, false));
    }

    @Test public void queueStartsEmpty() {
        LocalChatQueue.clear();
        assertEquals(0, LocalChatQueue.size());
    }

    @Test public void duplicateMessagesAreQueuedOnce() {
        LocalChatQueue.clear();
        LocalChatQueue.send("gg", 10000L);
        LocalChatQueue.send("gg", 10000L);
        assertEquals(1, LocalChatQueue.size());
        LocalChatQueue.clear();
    }

    @Test public void ignoresBlankMessages() {
        LocalChatQueue.clear();
        LocalChatQueue.send("");
        LocalChatQueue.send(null);
        assertEquals(0, LocalChatQueue.size());
    }

    @Test public void capsPendingMessages() {
        LocalChatQueue.clear();
        for (int index = 0; index < 100; index++) LocalChatQueue.send("/pmsg" + index, 10000L);
        assertTrue(LocalChatQueue.size() <= 32);
        LocalChatQueue.clear();
    }

    @Test public void clearDropsEverything() {
        LocalChatQueue.send("gg", 10000L);
        LocalChatQueue.clear();
        assertEquals(0, LocalChatQueue.size());
    }
}
