package dev.myah.command;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class CommandShoutMessageTest {
    @Test
    public void shoutsTheSavedMessage() {
        assertEquals("/shout Myah On Top!", CommandShoutMessage.shoutCommand("Myah On Top!"));
        assertNull(CommandShoutMessage.shoutCommand(""));
        assertNull(CommandShoutMessage.shoutCommand(null));
    }

    @Test
    public void cleansMessagesTheServerWouldReject() {
        assertEquals("Myah On Top!", CommandShoutMessage.normalize("  §cMyah   On\tTop! "));
        StringBuilder longMessage = new StringBuilder();
        for (int index = 0; index < 120; index++) longMessage.append('a');
        String normalized = CommandShoutMessage.normalize(longMessage.toString());
        assertEquals(CommandShoutMessage.MAX_MESSAGE_LENGTH, normalized.length());
        assertEquals(100, CommandShoutMessage.shoutCommand(normalized).length());
    }
}
