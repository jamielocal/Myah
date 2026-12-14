package dev.myah.ui;

import dev.myah.ui.screen.AccountsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

/**
 * Opens the accounts manager from its own click handling, so it works on screens whose
 * actionPerformed is not bridged (Lunar only hooks the main menu's). Returning false keeps
 * the host screen from also treating the click as one of its own buttons.
 */
final class AccountsShortcutButton extends GuiButton {
    static final int ID = 76125;
    private final GuiScreen parent;

    AccountsShortcutButton(GuiScreen parent, int x, int y, int width, int height) {
        super(ID, x, y, width, height, "Accounts");
        this.parent = parent;
    }

    @Override
    public boolean mousePressed(Minecraft minecraft, int mouseX, int mouseY) {
        if (!super.mousePressed(minecraft, mouseX, mouseY)) return false;
        playPressSound(minecraft.getSoundHandler());
        minecraft.displayGuiScreen(new AccountsScreen(parent));
        return false;
    }
}
