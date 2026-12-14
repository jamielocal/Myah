package dev.myah.forge;

import java.io.IOException;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import org.lwjgl.input.Keyboard;

/** Plain sign-in screen. The password is drawn masked and never passes through chat. */
final class MyahLoginScreen extends GuiScreen {
    private final MyahForge myah;
    private GuiTextField username;
    private GuiTextField password;
    private String status = "";

    MyahLoginScreen(MyahForge myah) { this.myah = myah; }

    @Override public void initGui() {
        Keyboard.enableRepeatEvents(true);
        int left = width / 2 - 100;
        String name = username == null ? myah.client().username() : username.getText();
        String secret = password == null ? "" : password.getText();
        username = new GuiTextField(0, fontRendererObj, left, height / 2 - 50, 200, 20);
        password = new GuiTextField(1, fontRendererObj, left, height / 2 - 20, 200, 20);
        username.setMaxStringLength(16);
        password.setMaxStringLength(128);
        username.setText(name);
        password.setText(secret);
        username.setFocused(true);
        buttonList.clear();
        buttonList.add(new GuiButton(1, left, height / 2 + 12, 98, 20, "Sign in"));
        buttonList.add(new GuiButton(2, left + 102, height / 2 + 12, 98, 20, "Register"));
        buttonList.add(new GuiButton(3, left, height / 2 + 36, 98, 20, "Sign out"));
        buttonList.add(new GuiButton(4, left + 102, height / 2 + 36, 98, 20, "Done"));
    }

    @Override public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }

    @Override protected void actionPerformed(GuiButton button) {
        if (button.id == 4) { mc.displayGuiScreen(null); return; }
        if (button.id == 3) { myah.signOut(); status = "Signed out"; return; }
        submit(button.id == 2);
    }

    private void submit(boolean register) {
        status = "Working...";
        myah.signIn(username.getText().trim(), password.getText(), register, result -> status = result);
    }

    @Override protected void keyTyped(char character, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) { mc.displayGuiScreen(null); return; }
        if (keyCode == Keyboard.KEY_TAB) {
            username.setFocused(!username.isFocused());
            password.setFocused(!username.isFocused());
            return;
        }
        if (keyCode == Keyboard.KEY_RETURN) { submit(false); return; }
        username.textboxKeyTyped(character, keyCode);
        password.textboxKeyTyped(character, keyCode);
    }

    @Override protected void mouseClicked(int x, int y, int button) throws IOException {
        super.mouseClicked(x, y, button);
        username.mouseClicked(x, y, button);
        password.mouseClicked(x, y, button);
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(fontRendererObj, myah.client().isSignedIn() ? "myah - " + myah.client().username() : "myah account",
            width / 2, height / 2 - 70, 0xFFFFFF);
        username.drawTextBox();
        // GuiTextField has no password mode: draw our own box with one * per character.
        int left = width / 2 - 100, top = height / 2 - 20;
        drawRect(left - 1, top - 1, left + 201, top + 21, password.isFocused() ? 0xFFFFFFFF : 0xFFA0A0A0);
        drawRect(left, top, left + 200, top + 20, 0xFF000000);
        String masked = password.getText().replaceAll(".", "*");
        fontRendererObj.drawStringWithShadow(fontRendererObj.trimStringToWidth(masked, 190), left + 4, top + 6, 0xE0E0E0);
        drawCenteredString(fontRendererObj, status, width / 2, height / 2 + 64, 0xAAAAAA);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
