package dev.myah.command;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class CommandPartyShortcutTest {
    @Test
    public void expandsToTheFullPartyCommand() {
        assertEquals("/p transfer Jamie", CommandPartyShortcut.expand("transfer", new String[] {"Jamie"}));
        assertEquals("/p kick Jamie", CommandPartyShortcut.expand("kick", new String[] {"Jamie"}));
        assertEquals("/p promote Jamie", CommandPartyShortcut.expand("promote", new String[] {"Jamie"}));
        assertNull(CommandPartyShortcut.expand("kick", new String[0]));
        assertNull(CommandPartyShortcut.expand("kick", new String[] {"two", "names"}));
        assertNull(CommandPartyShortcut.expand("kick", new String[] {"bad name!"}));
    }
}
