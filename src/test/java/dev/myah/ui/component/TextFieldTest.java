package dev.myah.ui.component;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public final class TextFieldTest {
    @Test
    public void masksEachPasswordCharacterOnce() {
        assertEquals("••", TextField.maskedValue("ab"));
    }
}
