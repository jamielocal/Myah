package dev.myah.ui.screen;

import dev.myah.core.MyahCore;
import dev.myah.render.font.FontManager;
import dev.myah.ui.UiTheme;
import dev.myah.user.UserService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** Read-only view of the signed-in user's Myah friends and their live presence. */
public final class FriendsScreen extends MyahScreen {
    private final GuiScreen parent;
    private final MyahCore core = MyahCore.get();
    private final FontManager fonts = core.fonts();
    private volatile List<UserService.FriendPresence> friends = Collections.emptyList();
    private volatile String status = "Loading friends...";
    private int scroll;

    public FriendsScreen(GuiScreen parent) { this.parent = parent; }

    @Override public void initGui() { refresh(); }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawMyahBackground();
        float panelWidth = Math.min(510F, width - 16F);
        float panelHeight = Math.min(430F, height - 16F);
        float x = (width - panelWidth) / 2F;
        float y = (height - panelHeight) / 2F;
        UiTheme.window(x, y, panelWidth, panelHeight);
        fonts.medium(18F).draw("Myah Friends", x + 22F, y + 20F, UiTheme.TEXT);
        fonts.regular(9F).draw("Live presence is refreshed when this screen opens.", x + 22F, y + 43F, UiTheme.MUTED);
        button("Refresh", x + panelWidth - 150F, y + 18F, 60F, 23F, mouseX, mouseY);
        button("Back", x + panelWidth - 78F, y + 18F, 56F, 23F, mouseX, mouseY);
        UiTheme.divider(x + 22F, y + 62F, panelWidth - 44F);

        if (friends.isEmpty()) {
            fonts.regular(10F).draw(status, x + 24F, y + 89F, UiTheme.MUTED);
            return;
        }
        int rows = visibleRows(panelHeight);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, friends.size() - rows)));
        for (int index = 0; index < rows && scroll + index < friends.size(); index++) {
            UserService.FriendPresence friend = friends.get(scroll + index);
            float top = y + 76F + index * 53F;
            UiTheme.panel(x + 22F, top, panelWidth - 44F, 45F, 5F, UiTheme.PANEL);
            fonts.medium(11F).draw(dev.myah.chat.PlayerNames.colorize(friend.getUsername()), x + 34F, top + 9F, UiTheme.TEXT);
            String minecraftName = friend.getMinecraftName().isEmpty() ? "Minecraft: offline" : "Minecraft: " + friend.getMinecraftName();
            fonts.regular(9F).draw(minecraftName, x + 34F, top + 26F, friend.getMinecraftName().isEmpty() ? UiTheme.DIM : UiTheme.ACCENT);
            String server = friend.getServer().isEmpty() ? "Offline" : "Server: " + fit(friend.getServer(), 34);
            fonts.regular(9F).draw(server, x + panelWidth - 192F, top + 26F, friend.getServer().isEmpty() ? UiTheme.DIM : UiTheme.MUTED);
        }
        if (friends.size() > rows) fonts.regular(8F).draw((scroll + 1) + "-" + Math.min(friends.size(), scroll + rows) + " of " + friends.size(), x + 24F, y + panelHeight - 18F, UiTheme.DIM);
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button) {
        float panelWidth = Math.min(510F, width - 16F);
        float panelHeight = Math.min(430F, height - 16F);
        float x = (width - panelWidth) / 2F;
        float y = (height - panelHeight) / 2F;
        if (button != 0) return;
        if (inside(mouseX, mouseY, x + panelWidth - 150F, y + 18F, 60F, 23F)) { refresh(); return; }
        if (inside(mouseX, mouseY, x + panelWidth - 78F, y + 18F, 56F, 23F)) close();
    }

    @Override public void handleMouseInput() throws java.io.IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) scroll = Math.max(0, Math.min(Math.max(0, friends.size() - visibleRows(Math.min(430F, height - 16F))), scroll + (wheel < 0 ? 1 : -1)));
    }

    @Override protected void keyTyped(char character, int keyCode) throws java.io.IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) { close(); return; }
        super.keyTyped(character, keyCode);
    }

    @Override public boolean doesGuiPauseGame() { return false; }

    private void refresh() {
        if (!core.users().isSignedIn()) { friends = Collections.emptyList(); status = "Sign in to a Myah account to view friends."; return; }
        status = "Loading friends...";
        core.users().listFriends().whenComplete((result, failure) -> Minecraft.getMinecraft().addScheduledTask(() -> {
            if (failure != null) { friends = Collections.emptyList(); status = message(failure); return; }
            List<UserService.FriendPresence> sorted = new ArrayList<UserService.FriendPresence>(result);
            Collections.sort(sorted, new Comparator<UserService.FriendPresence>() {
                @Override public int compare(UserService.FriendPresence first, UserService.FriendPresence second) {
                    return first.getUsername().compareToIgnoreCase(second.getUsername());
                }
            });
            friends = sorted;
            status = sorted.isEmpty() ? "No friends yet. Add one with /myah f <username>." : "";
            scroll = 0;
        }));
    }

    private int visibleRows(float panelHeight) { return Math.max(1, (int) ((panelHeight - 94F) / 53F)); }
    private void close() { mc.displayGuiScreen(parent); }
    private void button(String label, float x, float y, float width, float height, int mouseX, int mouseY) {
        UiTheme.control(x, y, width, height, UiTheme.CONTROL_RADIUS, inside(mouseX, mouseY, x, y, width, height));
        fonts.medium(9F).draw(label, x + (width - fonts.medium(9F).width(label)) / 2F, y + 7F, UiTheme.TEXT);
    }
    private static boolean inside(float mouseX, float mouseY, float x, float y, float width, float height) { return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height; }
    private static String fit(String value, int length) { return value.length() <= length ? value : value.substring(0, length - 3) + "..."; }
    private static String message(Throwable failure) { String value = failure.getMessage(); return value == null || value.trim().isEmpty() ? "Friend list unavailable" : value.replaceAll("[\\r\\n]", " "); }
}
