package dev.myah.ui.screen;

import dev.myah.render.RenderPrimitives;
import dev.myah.render.ScreenBlur;
import dev.myah.ui.UiTheme;
import net.minecraft.client.gui.GuiScreen;

/** Shared dark menu backdrop over the captured world blur, with a faint accent wash. */
abstract class MyahScreen extends GuiScreen {
    protected final void drawMyahBackground() {
        ScreenBlur.draw();
        RenderPrimitives.verticalGradient(0F, 0F, width, height, 0x9A07080C, 0xC8040508);
        RenderPrimitives.verticalGradient(0F, 0F, width, height * .5F,
            RenderPrimitives.withAlpha(UiTheme.ACCENT, 0x14), 0x00000000);
    }
}
