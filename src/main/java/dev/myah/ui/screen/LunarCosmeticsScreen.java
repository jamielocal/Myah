package dev.myah.ui.screen;

import dev.myah.config.MyahConfig;
import dev.myah.core.MyahCore;
import dev.myah.cosmetic.CosmeticCatalog;
import dev.myah.cosmetic.CosmeticUnlocker;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.ui.UiTheme;
import dev.myah.ui.component.Button;
import dev.myah.ui.component.UiComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * Local-only Lunar cosmetic wardrobe.
 *
 * Everything shown here is client-side: selecting an entry stores it in myah's config and
 * the lunar bridge answers the client's own ownership query. The account is never modified
 * and nothing is sent over the network, so other players still see what you actually own.
 */
public final class LunarCosmeticsScreen extends MyahScreen {
    private static final int VISIBLE_ROWS = 8;

    private final GuiScreen parent;
    private final MyahCore core = MyahCore.get();
    private final FontManager fonts = core.fonts();
    private final MyahConfig.Cosmetics settings = core.config().get().cosmetics;
    private final List<UiComponent> controls = new ArrayList<UiComponent>();
    private final List<String> slots = new ArrayList<String>();
    private int slotIndex;
    private int scroll;
    private int selectedId = -1;
    /** Cached rows for the current slot so drawScreen/mouseClicked do not rebuild them. */
    private List<CosmeticCatalog.Entry> rowCache = java.util.Collections.emptyList();
    private Integer equippedCache;
    /** Slot labels are static per slot; without this the rail allocates 27 strings a frame. */
    private final java.util.Map<String, String> labelCache = new java.util.HashMap<String, String>();
    private String notice = "";

    public LunarCosmeticsScreen(GuiScreen parent) { this.parent = parent; }

    private CosmeticUnlocker unlocker() { return core.cosmetics().unlocker(); }

    @Override public void initGui() {
        Keyboard.enableRepeatEvents(true);
        // Pull Lunar's live registry on open so the wardrobe lists this build's real entries.
        core.cosmetics().lunarCosmetics().refresh();
        slots.clear();
        slots.addAll(CosmeticCatalog.activeSlots());
        rebuild();
    }

    @Override public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }

    private void rebuild() {
        controls.clear();
        rowCache = CosmeticCatalog.entries(currentSlot());
        equippedCache = unlocker().equippedId(currentSlot());
        scroll = 0;
        addButton("Back", 508, 20, 72, () -> mc.displayGuiScreen(parent));
        addButton(settings.enabled ? "Cosmetics: on" : "Cosmetics: off", 396, 20, 104, () -> {
            settings.enabled = !settings.enabled;
            save();
            rebuild();
        });
        addButton(settings.unlockAll ? "Unlock all: on" : "Unlock all: off", 20, 316, 160, () -> {
            settings.unlockAll = !settings.unlockAll;
            settings.enabled = true;
            if (settings.unlockAll) unlocker().unlockAll(); else unlocker().lockAll();
            notice = unlocker().status();
            save();
            rebuild();
        });
        addButton(settings.renderLockedLocally ? "Draw locked: myah" : "Draw locked: lunar", 188, 316, 200, () -> {
            settings.renderLockedLocally = !settings.renderLockedLocally;
            save();
            rebuild();
        });
        addButton("Equip", 396, 316, 88, this::equipSelected);
        addButton("Clear", 492, 316, 88, this::clearSlot);
    }

    private void addButton(String label, int x, int y, int width, Runnable action) {
        controls.add(new Button(fonts, label, action).bounds(x, y, width, 24));
    }

    private String currentSlot() { return slots.get(slotIndex); }

    private List<CosmeticCatalog.Entry> entries() { return rowCache; }

    private void equipSelected() {
        CosmeticCatalog.Entry entry = selected();
        if (entry == null) { notice = "Pick a cosmetic first."; return; }
        notice = unlocker().equip(currentSlot(), entry.id) ? "Equipped " + entry.display() : unlocker().status();
        save();
        rebuild();
    }

    private void clearSlot() {
        equippedCache = null;
        unlocker().unequip(currentSlot());
        notice = unlocker().status();
        save();
    }

    private CosmeticCatalog.Entry selected() {
        for (CosmeticCatalog.Entry entry : entries()) {
            if (entry.id == selectedId) { return entry; }
        }
        return null;
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawMyahBackground();
        int mx = localX(mouseX);
        int my = localY(mouseY);
        GlStateManager.pushMatrix();
        GlStateManager.translate(left(), top(), 0F);
        GlStateManager.scale(uiScale(), uiScale(), 1F);
        try {
            UiTheme.window(0, 0, 600, 380);
            fonts.medium(18F).draw("Lunar cosmetics", 20, 20, UiTheme.TEXT);
            fonts.regular(9F).draw("Local only - other players see your real cosmetics", 20, 41, UiTheme.DIM);
            UiTheme.divider(20, 60, 560);

            // Slot rail on the left.
            for (int index = 0; index < slots.size(); index++) {
                String slot = slots.get(index);
                int column = index / 8;
                int row = index % 8;
                float x = 20 + column * 96;
                float y = 72 + row * 21;
                boolean active = index == slotIndex;
                boolean hovered = inside(mx, my, x, y, 92, 19);
                UiTheme.control(x, y, 92, 19, 4F, hovered && !active, active);
                int color = active ? UiTheme.TEXT : hovered ? UiTheme.MUTED : UiTheme.DIM;
                fonts.regular(9F).draw(label(slot), x + 8, y + 5, color);
            }

            // Entry list.
            List<CosmeticCatalog.Entry> entries = entries();
            clampScroll(entries.size());
            fonts.regular(10F).draw(label(currentSlot()), 216, 72, UiTheme.MUTED);
            fonts.regular(8F).draw(entries.size() + " entries - click to select, Equip to apply", 216, 86, UiTheme.DIM);
            for (int index = 0; index < VISIBLE_ROWS && scroll + index < entries.size(); index++) {
                CosmeticCatalog.Entry entry = entries.get(scroll + index);
                float y = 100 + index * 24;
                boolean chosen = entry.id == selectedId;
                boolean owned = unlocker().owns(entry.slot, entry.id);
                UiTheme.control(216, y, 364, 22, 4F, inside(mx, my, 216, y, 364, 22) && !chosen, chosen);
                fonts.regular(10F).draw(entry.name, 226, y + 3, chosen ? UiTheme.TEXT : UiTheme.MUTED);
                fonts.regular(8F).draw(entry.rarity.isEmpty() ? entry.slot : entry.rarity, 226, y + 13, UiTheme.DIM);
                Integer equippedId = equippedCache;
                boolean equipped = equippedId != null && equippedId.intValue() == entry.id;
                String tag = equipped ? "equipped" : owned ? "unlocked" : "locked";
                int color = equipped ? UiTheme.ACCENT
                    : owned ? UiTheme.MUTED : UiTheme.DISABLED;
                fonts.regular(8F).draw(tag, 556 - fonts.regular(8F).width(tag), y + 7, color);
            }

            for (UiComponent control : controls) { control.render(mx, my, partialTicks); }
            String status = !notice.isEmpty() ? notice
                : !unlocker().enabled() ? "Enable cosmetics above to unlock locally"
                : unlocker().status();
            fonts.regular(9F).draw(fit(status, 552), 20, 350, UiTheme.MUTED);
            String bridge = "bridge: " + core.cosmetics().lunarCosmetics().status();
            fonts.regular(8F).draw(fit(bridge, 200), 380, 355, UiTheme.DIM);
        } finally {
            GlStateManager.popMatrix();
            RenderPrimitives.restoreHudState();
        }
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button) {
        int mx = localX(mouseX);
        int my = localY(mouseY);
        for (int index = 0; index < slots.size(); index++) {
            int column = index / 8;
            int row = index % 8;
            if (button == 0 && inside(mx, my, 20 + column * 96, 72 + row * 21, 92, 19)) {
                slotIndex = index;
                selectedId = -1;
                scroll = 0;
                notice = "";
                rebuild();
                return;
            }
        }
        List<CosmeticCatalog.Entry> entries = entries();
        clampScroll(entries.size());
        for (int index = 0; index < VISIBLE_ROWS && scroll + index < entries.size(); index++) {
            if (button == 0 && inside(mx, my, 216, 100 + index * 24, 364, 22)) {
                CosmeticCatalog.Entry entry = entries.get(scroll + index);
                selectedId = entry.id;
                unlocker().unlock(entry.slot, entry.id);
                notice = entry.display() + " selected";
                save();
                return;
            }
        }
        for (UiComponent control : controls) { if (control.mouseClicked(mx, my, button)) { return; } }
    }

    @Override public void handleMouseInput() throws java.io.IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            scroll += wheel < 0 ? 2 : -2;
            clampScroll(entries().size());
        }
    }

    @Override protected void keyTyped(char character, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) { mc.displayGuiScreen(parent); }
    }

    @Override public boolean doesGuiPauseGame() { return false; }

    private void save() { core.config().saveSoon(); }
    private float uiScale() { return Math.min(1F, Math.min((width - 16F) / 600F, (height - 16F) / 380F)); }
    private float left() { return (width - 600F * uiScale()) / 2F; }
    private float top() { return (height - 380F * uiScale()) / 2F; }
    private int localX(int value) { return (int) ((value - left()) / uiScale()); }
    private int localY(int value) { return (int) ((value - top()) / uiScale()); }
    private void clampScroll(int size) { scroll = Math.max(0, Math.min(scroll, size - VISIBLE_ROWS)); }

    private String fit(String text, float available) {
        String value = text == null ? "" : text;
        // Binary-search the cut instead of trimming one char at a time every frame.
        if (fonts.regular(9F).width(value) <= available) return value;
        int low = 0;
        int high = value.length();
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            if (fonts.regular(9F).width(value.substring(0, mid)) <= available) low = mid; else high = mid - 1;
        }
        return value.substring(0, low);
    }

    /** Turns a catalog slot id into a menu label. */
    private String label(String slot) {
        String cached = labelCache.get(slot);
        if (cached != null) return cached;
        String value = slot.substring(0, 1).toUpperCase(Locale.ROOT) + slot.substring(1);
        labelCache.put(slot, value);
        return value;
    }

    private static boolean inside(float mx, float my, float x, float y, float width, float height) {
        return mx >= x && mx < x + width && my >= y && my < y + height;
    }
}
