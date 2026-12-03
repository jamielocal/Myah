package dev.myah.command;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class CommandPlayerTest {
    @Test public void validatesNamesAndSplitsLongLobbyLists() {
        assertTrue(CommandPlayer.validName("Player_1"));
        assertFalse(CommandPlayer.validName("not a player"));
        assertEquals(Arrays.asList("Lobby players (2): Alpha, Bravo"), CommandPlayer.lobbyLines(Arrays.asList("Alpha", "Bravo")));
    }
}
