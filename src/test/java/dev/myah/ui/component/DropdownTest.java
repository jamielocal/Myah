package dev.myah.ui.component;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public final class DropdownTest {
    @Test public void excludesTheBottomEdgeFromMenuSelection() {
        String[] selected = { "Account" };
        Dropdown dropdown = new Dropdown(null, Arrays.asList("Account", "None"),
            () -> selected[0], value -> selected[0] = value);
        dropdown.bounds(0, 0, 100, 24);
        dropdown.mouseClicked(10, 10, 0);
        assertTrue(dropdown.mouseClicked(10, 70, 0));
        assertEquals("None", selected[0]);
        dropdown.mouseClicked(10, 10, 0);
        assertFalse(dropdown.mouseClicked(10, 71, 0));
        assertEquals("None", selected[0]);
    }
}
