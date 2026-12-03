package dev.myah.command;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public final class CommandMyahTest {
    @Test public void completesLogCommandsAndIncludesUsage() {
        CommandMyah command = new CommandMyah();
        assertTrue(command.getCommandUsage(null).contains("log <all|off|status>"));
        assertTrue(command.addTabCompletionOptions(null, new String[] {"lo"}, null).contains("log"));
        assertEquals(java.util.Arrays.asList("all", "off", "status"),
            command.addTabCompletionOptions(null, new String[] {"log", ""}, null));
    }

    @Test
    public void mapsGameAliasesToHypixelBedWarsQueues() {
        assertEquals("bedwars_four_four", CommandMyah.gameQueueId("4v"));
        assertEquals("bedwars_four_three", CommandMyah.gameQueueId("3v"));
        assertEquals("bedwars_eight_two", CommandMyah.gameQueueId("2v"));
        assertEquals("bedwars_eight_one", CommandMyah.gameQueueId("1v"));
        assertNull(CommandMyah.gameQueueId("stats"));
    }
}
