package dev.myah.chat;

import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public final class PlayerNamesTest {
    @Test public void usesLastTeamColorAndIgnoresStyles() {
        assertEquals("\u00a7c", PlayerNames.teamColor("\u00a7a[R] \u00a7c\u00a7l"));
        assertEquals("", PlayerNames.teamColor("\u00a7c\u00a7r"));
        assertEquals("", PlayerNames.teamColor(null));
    }

    @Test public void colorsWholeNamesCaseInsensitivelyAndRestoresSurroundingText() {
        Map<String, String> colors = new HashMap<String, String>();
        colors.put("alex", "\u00a7c");
        colors.put("blue_2", "\u00a79");
        assertEquals("\u00a7f\u00a7cAlex\u00a7f hit \u00a79BLUE_2\u00a7f! Alexander alex2",
            PlayerNames.colorize("\u00a7fAlex hit BLUE_2! Alexander alex2", colors));
        assertEquals("\u00a7cAlex\u00a7r — Iron Armor", PlayerNames.colorize("Alex — Iron Armor", colors));
    }

    @Test public void handlesRepeatedNamesAndPreservesOtherFormatting() {
        Map<String, String> colors = new HashMap<String, String>();
        colors.put("alex", "\u00a7c");
        assertEquals("\u00a77[myah] \u00a7cAlex\u00a77 / \u00a7cAlex\u00a77",
            PlayerNames.colorize("\u00a77[myah] Alex / Alex", colors));
    }
}
