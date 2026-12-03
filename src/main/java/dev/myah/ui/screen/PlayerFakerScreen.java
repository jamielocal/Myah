package dev.myah.ui.screen;

import dev.myah.api.flags.PlayerFlag;
import dev.myah.api.stats.PlayerStatsResult;
import dev.myah.core.MyahCore;
import dev.myah.player.TrackedPlayer;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.ui.component.TextField;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.lwjgl.input.Keyboard;

/** Session-only editor for the currently tracked BedWars roster. */
public final class PlayerFakerScreen extends MyahScreen {
    private final MyahCore core = MyahCore.get();
    private final FontManager fonts = core.fonts();
    private final List<TextField> fields = new ArrayList<TextField>();
    private TextField name;
    private TextField stars;
    private TextField fkdr;
    private TextField kdr;
    private TextField wlr;
    private TextField winstreak;
    private TextField urchinTags;
    private UUID selected;
    private String status = "Select a player, change any values, then save.";

    @Override public void initGui() {
        name = field("Fake name");
        stars = field("Stars");
        fkdr = field("FKDR");
        kdr = field("KDR");
        wlr = field("WLR");
        winstreak = field("Winstreak");
        urchinTags = field("Urchin tags, comma separated");
        select(first(snapshot()));
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawMyahBackground();
        List<TrackedPlayer> players = snapshot();
        TrackedPlayer current = selected(players);
        if (current == null && !players.isEmpty()) {
            select(players.get(0));
            current = players.get(0);
        }
        float x = width / 2F - 280F;
        float y = height / 2F - 185F;
        RenderPrimitives.roundedRect(x, y, 560F, 370F, 9F, 0xF014171C);
        fonts.medium(17F).draw("Player Faker", x + 20F, y + 17F, 0xFFF2F3F5);
        fonts.regular(9F).draw("Local display only — leave a field blank to keep provider data", x + 20F, y + 39F, 0xFFAEB3BB);
        RenderPrimitives.rect(x + 178F, y + 57F, 1F, 292F, 0xFF292D34);

        drawRoster(players, x, y, mouseX, mouseY);
        if (current == null) {
            fonts.regular(10F).draw("No tracked players yet.", x + 204F, y + 95F, 0xFFAEB3BB);
            fonts.regular(9F).draw("Use /who on game start or GenDiscovery.", x + 204F, y + 114F, 0xFF777D87);
            return;
        }
        drawEditor(current, x, y, mouseX, mouseY, partialTicks);
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button) {
        float x = width / 2F - 280F;
        float y = height / 2F - 185F;
        List<TrackedPlayer> players = snapshot();
        for (int index = 0; index < players.size() && index < 16; index++) {
            float top = y + 78F + index * 18F;
            if (button == 0 && mouseX >= x + 10F && mouseX <= x + 168F && mouseY >= top && mouseY <= top + 17F) {
                select(players.get(index));
                return;
            }
        }
        TrackedPlayer current = selected(players);
        if (current == null) return;
        for (TextField field : fields) field.mouseClicked(mouseX, mouseY, button);
        if (button == 0 && inside(mouseX, mouseY, x + 204F, y + 306F, 105F, 25F)) save(current);
        if (button == 0 && inside(mouseX, mouseY, x + 318F, y + 306F, 105F, 25F)) clear(current);
    }

    @Override protected void keyTyped(char character, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) { mc.displayGuiScreen(null); return; }
        for (TextField field : fields) if (field.keyTyped(character, keyCode)) return;
    }

    @Override public boolean doesGuiPauseGame() { return false; }

    private void drawRoster(List<TrackedPlayer> players, float x, float y, int mouseX, int mouseY) {
        fonts.medium(10F).draw("CURRENT PLAYERS", x + 14F, y + 62F, 0xFF8F9EAE);
        for (int index = 0; index < players.size() && index < 16; index++) {
            TrackedPlayer player = players.get(index);
            float top = y + 78F + index * 18F;
            boolean active = player.getUuid().equals(selected);
            boolean hovered = inside(mouseX, mouseY, x + 10F, top - 2F, 158F, 17F);
            if (active || hovered) RenderPrimitives.roundedRect(x + 10F, top - 2F, 158F, 17F, 3F, active ? 0xFF2B3038 : 0xFF20242B);
            String display = core.displayOverrides().name(player);
            fonts.regular(10F).draw(display, x + 17F, top + 1F, active ? 0xFFF2F3F5 : 0xFFD0D3D8);
            if (core.displayOverrides().has(player.getUuid())) fonts.regular(8F).draw("FAKE", x + 137F, top + 2F, 0xFF8F9EAE);
        }
    }

    private void drawEditor(TrackedPlayer player, float x, float y, int mouseX, int mouseY, float partialTicks) {
        fonts.medium(11F).draw("EDIT " + core.displayOverrides().name(player).toUpperCase(java.util.Locale.ROOT), x + 204F, y + 62F, 0xFFF2F3F5);
        PlayerStatsResult actual = player.getStats();
        if (actual != null && actual.isAvailable()) fonts.regular(8F).draw("Real: " + actual.getStars() + "★  " + ratio(actual.getFkdr()) + " FKDR", x + 204F, y + 74F, 0xFF777D87);
        drawField("Name", name, x + 204F, y + 82F, 220F, mouseX, mouseY, partialTicks);
        drawField("Stars", stars, x + 204F, y + 128F, 100F, mouseX, mouseY, partialTicks);
        drawField("FKDR", fkdr, x + 324F, y + 128F, 100F, mouseX, mouseY, partialTicks);
        drawField("KDR", kdr, x + 204F, y + 174F, 100F, mouseX, mouseY, partialTicks);
        drawField("WLR", wlr, x + 324F, y + 174F, 100F, mouseX, mouseY, partialTicks);
        drawField("Winstreak", winstreak, x + 204F, y + 220F, 100F, mouseX, mouseY, partialTicks);
        drawField("Urchin tags", urchinTags, x + 324F, y + 220F, 210F, mouseX, mouseY, partialTicks);
        button("Save", x + 204F, y + 306F, 0xFF2B5D55);
        button("Clear", x + 318F, y + 306F, 0xFF3A3034);
        fonts.regular(9F).draw(status, x + 204F, y + 343F, 0xFFAEB3BB);
    }

    private void drawField(String label, TextField field, float x, float y, float width, int mouseX, int mouseY, float partialTicks) {
        fonts.regular(8F).draw(label.toUpperCase(java.util.Locale.ROOT), x, y, 0xFF777D87);
        field.bounds(x, y + 11F, width, 24F).render(mouseX, mouseY, partialTicks);
    }

    private void button(String label, float x, float y, int color) {
        RenderPrimitives.roundedRect(x, y, 105F, 25F, 4F, color);
        fonts.medium(9F).draw(label, x + (105F - fonts.medium(9F).width(label)) / 2F, y + 8F, 0xFFF2F3F5);
    }

    private void save(TrackedPlayer player) {
        try {
            core.displayOverrides().apply(player.getUuid(), name.getValue(), stars.getValue(), fkdr.getValue(), kdr.getValue(),
                wlr.getValue(), winstreak.getValue(), urchinTags.getValue());
            status = "Saved local display override.";
        } catch (IllegalArgumentException failure) {
            status = failure.getMessage();
        }
    }

    private void clear(TrackedPlayer player) {
        core.displayOverrides().clear(player.getUuid());
        select(player);
        status = "Cleared local display override.";
    }

    private void select(TrackedPlayer player) {
        if (player == null) return;
        selected = player.getUuid();
        PlayerStatsResult statsValue = core.displayOverrides().stats(player);
        name.setValue(""); stars.setValue(""); fkdr.setValue(""); kdr.setValue(""); wlr.setValue(""); winstreak.setValue(""); urchinTags.setValue("");
        if (core.displayOverrides().has(player.getUuid())) status = "Override active; enter replacements or Clear it.";
    }

    private static String ratio(double value) { return String.format(java.util.Locale.ROOT, "%.2f", value); }

    private String urchinTags(TrackedPlayer player) {
        StringBuilder result = new StringBuilder();
        for (PlayerFlag flag : core.displayOverrides().flags(player)) {
            if (!"urchin".equalsIgnoreCase(flag.getProviderId())) continue;
            if (result.length() > 0) result.append(", ");
            result.append(flag.getTag());
        }
        return result.toString();
    }

    private List<TrackedPlayer> snapshot() { return new ArrayList<TrackedPlayer>(core.players().snapshot()); }
    private static TrackedPlayer first(Collection<TrackedPlayer> players) { return players.isEmpty() ? null : players.iterator().next(); }
    private TrackedPlayer selected(List<TrackedPlayer> players) { for (TrackedPlayer player : players) if (player.getUuid().equals(selected)) return player; return null; }
    private TextField field(String hint) { TextField field = new TextField(fonts, hint, false); fields.add(field); return field; }
    private static boolean inside(float mouseX, float mouseY, float x, float y, float width, float height) { return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height; }
}
