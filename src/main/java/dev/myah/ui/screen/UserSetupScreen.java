package dev.myah.ui.screen;

import dev.myah.core.MyahCore;
import dev.myah.render.font.FontManager;
import dev.myah.ui.UiTheme;
import dev.myah.ui.component.Button;
import dev.myah.ui.component.TextField;
import dev.myah.user.UserService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

/** First-run choice for optional myah presence. */
public final class UserSetupScreen extends MyahScreen {
    private final GuiScreen parent;
    private final MyahCore core = MyahCore.get();
    private final FontManager fonts = core.fonts();
    private boolean accountForm;
    private boolean busy;
    private String status = "";
    private TextField username;
    private TextField password;
    private Button useAccount;
    private Button useGuest;
    private Button register;
    private Button signIn;
    private Button back;

    public UserSetupScreen(GuiScreen parent) { this.parent = parent; }

    @Override public void initGui() {
        super.initGui();
        Keyboard.enableRepeatEvents(true);
        username = new TextField(fonts, "Username", false);
        username.setValue(core.config().get().users.username);
        password = new TextField(fonts, "Password (12+ characters)", true);
        useAccount = new Button(fonts, "Use an Account", () -> accountForm = true).primary();
        useGuest = new Button(fonts, "Don't Use an Account", this::useGuest);
        register = new Button(fonts, "Create Account", () -> authenticate(true));
        signIn = new Button(fonts, "Sign In", () -> authenticate(false)).primary();
        back = new Button(fonts, "Back", () -> accountForm = false).ghost();
    }

    @Override public void onGuiClosed() { Keyboard.enableRepeatEvents(false); super.onGuiClosed(); }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawMyahBackground();
        if (accountForm) drawAccountForm(mouseX, mouseY, partialTicks);
        else drawChoice(mouseX, mouseY, partialTicks);
    }

    private void drawChoice(int mouseX, int mouseY, float partialTicks) {
        float width = 410F, height = 202F, x = (this.width - width) / 2F, y = (this.height - height) / 2F;
        UiTheme.window(x, y, width, height);
        fonts.medium(19).draw("Welcome to myah", x + 24F, y + 22F, UiTheme.TEXT);
        fonts.regular(10).draw("Choose how you want to use myah.", x + 24F, y + 49F, UiTheme.MUTED);
        UiTheme.divider(x + 24F, y + 67F, width - 48F);
        useAccount.bounds(x + 24F, y + 87F, width - 48F, 32F).render(mouseX, mouseY, partialTicks);
        fonts.regular(9).draw("See other myah users in the player overlay.", x + 34F, y + 124F, UiTheme.MUTED);
        useGuest.bounds(x + 24F, y + 145F, width - 48F, 32F).render(mouseX, mouseY, partialTicks);
        fonts.regular(9).draw("Stay a guest. myah will not contact the user service.", x + 34F, y + 182F, UiTheme.MUTED);
    }

    private void drawAccountForm(int mouseX, int mouseY, float partialTicks) {
        float width = 450F, height = 242F, x = (this.width - width) / 2F, y = (this.height - height) / 2F;
        UiTheme.window(x, y, width, height);
        fonts.medium(19).draw("myah Account", x + 24F, y + 22F, UiTheme.TEXT);
        fonts.regular(9).draw("Connects securely to the myah user service.", x + 24F, y + 48F, UiTheme.MUTED);
        fonts.regular(9).draw("Do not use an important password.", x + 24F, y + 62F, UiTheme.MUTED);
        UiTheme.divider(x + 24F, y + 78F, width - 48F);
        UiTheme.fieldLabel(fonts, "Username", x + 24F, y + 97F);
        username.bounds(x + 24F, y + 109F, width - 48F, 28F).render(mouseX, mouseY, partialTicks);
        UiTheme.fieldLabel(fonts, "Password", x + 24F, y + 153F);
        password.bounds(x + 24F, y + 165F, width - 48F, 28F).render(mouseX, mouseY, partialTicks);
        register.bounds(x + 24F, y + 205F, 112F, 26F).render(mouseX, mouseY, partialTicks);
        signIn.bounds(x + 144F, y + 205F, 82F, 26F).render(mouseX, mouseY, partialTicks);
        back.bounds(x + width - 86F, y + 205F, 62F, 26F).render(mouseX, mouseY, partialTicks);
        if (!status.isEmpty()) fonts.regular(9).draw(status, x + 236F, y + 213F, UiTheme.MUTED);
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button) throws java.io.IOException {
        super.mouseClicked(mouseX, mouseY, button);
        if (!accountForm) { if (useAccount.mouseClicked(mouseX, mouseY, button) || useGuest.mouseClicked(mouseX, mouseY, button)) return; }
        else if (username.mouseClicked(mouseX, mouseY, button)
            || password.mouseClicked(mouseX, mouseY, button) || register.mouseClicked(mouseX, mouseY, button)
            || signIn.mouseClicked(mouseX, mouseY, button) || back.mouseClicked(mouseX, mouseY, button)) return;
    }

    @Override protected void keyTyped(char character, int keyCode) throws java.io.IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) { if (accountForm) accountForm = false; else useGuest(); return; }
        if (accountForm && (username.keyTyped(character, keyCode) || password.keyTyped(character, keyCode))) return;
        super.keyTyped(character, keyCode);
    }

    private void authenticate(boolean creatingAccount) {
        if (busy) return;
        busy = true;
        status = creatingAccount ? "Creating account..." : "Signing in...";
        UserService users = core.users();
        String submittedPassword = password.getValue();
        (creatingAccount ? users.register(username.getValue(), submittedPassword)
            : users.signIn(username.getValue(), submittedPassword)).whenComplete((result, failure) ->
                Minecraft.getMinecraft().addScheduledTask(() -> {
                    busy = false;
                    if (failure != null) {
                        dev.myah.debug.MyahLog.enableDebugForFailure("Myah account login", failure);
                        if (UserService.unavailable(failure)) { users.dismissUnavailableService(); core.config().saveSoon(); close(); return; }
                        status = message(failure);
                        return;
                    }
                    users.accept(result);
                    core.config().saveSoon();
                    password.setValue("");
                    close();
                }));
    }

    private void useGuest() { core.users().useGuest(); core.config().saveSoon(); close(); }
    private void close() { mc.displayGuiScreen(parent == null ? new GuiMainMenu() : parent); }
    private static String message(Throwable failure) { String value = failure.getMessage(); return value == null || value.trim().isEmpty() ? "Sign in failed" : value.replaceAll("[\\r\\n]", " "); }
    @Override public boolean doesGuiPauseGame() { return false; }
}
