package dev.myah.ui.screen;

import dev.myah.config.MyahConfig;
import dev.myah.core.MyahCore;
import dev.myah.cosmetic.CapeCatalog;
import dev.myah.cosmetic.CapeImages;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.ui.UiTheme;
import dev.myah.ui.component.Button;
import dev.myah.ui.component.Dropdown;
import dev.myah.ui.component.TextField;
import dev.myah.ui.component.UiComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** A compact wardrobe over the same saved settings used by the player layers. */
public final class CosmeticsScreen extends MyahScreen {
    private final GuiScreen parent;
    private final MyahCore core = MyahCore.get();
    private final FontManager fonts = core.fonts();
    private final MyahConfig.Cosmetics settings = core.config().get().cosmetics;
    private final List<UiComponent> controls = new ArrayList<UiComponent>();
    private final List<TextField> fields = new ArrayList<TextField>();
    private final List<String> labels = new ArrayList<String>();
    private Dropdown sources;
    private TextField search;
    private boolean wingsTab;
    private int scroll;
    private String error = "";

    public CosmeticsScreen(GuiScreen parent) { this.parent = parent; }

    @Override public void initGui() {
        Keyboard.enableRepeatEvents(true);
        rebuild();
    }

    @Override public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }

    private void rebuild() {
        controls.clear();
        fields.clear();
        labels.clear();
        scroll = 0;
        error = "";
        addButton("Capes", 20, 54, 80, () -> { wingsTab = false; rebuild(); });
        addButton("Wings", 108, 54, 80, () -> { wingsTab = true; rebuild(); });
        addButton(settings.enabled ? "Enabled" : "Disabled", 420, 20, 80, () -> {
            settings.enabled = !settings.enabled; save(); rebuild();
        });
        addButton("Back", 508, 20, 72, () -> mc.displayGuiScreen(parent));
        addButton("Lunar", 484, 54, 96, () -> mc.displayGuiScreen(new LunarCosmeticsScreen(this)));
        addButton("Reload", 484, 339, 96, () -> core.cosmetics().reload());
        if (!wingsTab) addButton(settings.clothCapes ? "Cloth capes: on" : "Cloth capes: off", 196, 54, 172, () -> {
            settings.clothCapes = !settings.clothCapes; save(); rebuild();
        });
        if (wingsTab) {
            addButton(settings.wings ? "Wings: on" : "Wings: off", 20, 95, 160, () -> {
                settings.wings = !settings.wings; settings.enabled = true; save(); rebuild();
            });
            field("Wing color (hex)", settings.wingColor);
            field("Size (0.5 - 1.5)", String.valueOf(settings.wingScale));
            field("Flap speed (0 - 2)", String.valueOf(settings.wingSpeed));
            addButton("Apply wings", 20, 301, 160, this::apply);
            return;
        }
        sources = new Dropdown(fonts, CapeCatalog.SOURCES, () -> settings.capeSource, value -> {
            settings.capeSource = value; settings.enabled = true; save(); rebuild();
        });
        sources.bounds(130, 90, 238, 24);
        search = new TextField(fonts, "Search Minecraft capes...", false);
        search.bounds(20, 125, 348, 24);
        if ("OptiFine".equals(settings.capeSource)) {
            addButton(settings.optifineStyle + "  >", 130, 123, 238, () -> {
                settings.optifineStyle = CapeCatalog.OPTIFINE_STYLES.get(
                    (CapeCatalog.OPTIFINE_STYLES.indexOf(settings.optifineStyle) + 1) % CapeCatalog.OPTIFINE_STYLES.size());
                save(); rebuild();
            });
            if ("Username".equals(settings.optifineStyle)) { field("Username (blank = you)", settings.optifineUsername); }
            if ("Custom".equals(settings.optifineStyle)) {
                field("Top (hex)", settings.colorTop);
                field("Bottom (hex)", settings.colorBottom);
                field("OF letters (hex)", settings.colorText);
                field("Shadow (hex)", settings.colorShadow);
            }
        } else if ("Remote Cloak".equals(settings.capeSource)) {
            field("HTTPS cloak URL", settings.remoteCloakUrl);
        } else if ("Banner".equals(settings.capeSource)) {
            field("Banner code / editor URL", settings.banner);
            field("Top (hex)", settings.colorTop);
            field("Bottom (hex)", settings.colorBottom);
            addButton("Align: " + settings.bannerAlignment, 20, 272, 160, () -> {
                if (!apply()) { return; }
                settings.bannerAlignment = CapeCatalog.ALIGNMENTS.get((CapeCatalog.ALIGNMENTS.indexOf(settings.bannerAlignment) + 1) % 4);
                save(); rebuild();
            });
        } else if ("Custom PNG".equals(settings.capeSource)) {
            field("PNG filename", settings.customFile);
        }
        if (!fields.isEmpty()) { addButton("Apply cape", 20, 301, 160, this::apply); }
    }

    private void field(String label, String value) {
        TextField field = new TextField(fonts, label, false);
        field.setValue(value);
        field.bounds(168, 160 + fields.size() * 33, 200, 24);
        fields.add(field);
        labels.add(label);
    }

    private void addButton(String label, int x, int y, int width, Runnable action) {
        controls.add(new Button(fonts, label, action).bounds(x, y, width, 24));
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
            fonts.medium(18F).draw("Cosmetics", 20, 20, UiTheme.TEXT);
            fonts.regular(9F).draw("Share built-in styles in myah Users settings", 204, 28, UiTheme.MUTED);
            UiTheme.divider(20, 83, 560);
            UiTheme.panel(388, 90, 192, 234, 6F, UiTheme.PANEL);
            preview(partialTicks);
            if (wingsTab) {
                fonts.regular(9F).draw("Animated dragon wings", 20, 132, UiTheme.MUTED);
            } else {
                fonts.regular(10F).draw("Cape source", 20, 97, UiTheme.MUTED);
                if ("Minecraft".equals(settings.capeSource)) {
                    search.render(mx, my, partialTicks);
                    List<CapeCatalog.Entry> entries = filtered();
                    clampScroll(entries.size());
                    for (int index = 0; index < 7 && scroll + index < entries.size(); index++) {
                        CapeCatalog.Entry entry = entries.get(scroll + index);
                        float y = 155 + index * 23;
                        boolean selected = entry.id.equals(settings.minecraftCape);
                        UiTheme.control(20, y, 348, 21, 3F, inside(mx, my, 20, y, 348, 21), selected);
                        fonts.regular(10F).draw(entry.name, 30, y + 5, selected ? UiTheme.TEXT : UiTheme.MUTED);
                    }
                    fonts.regular(8F).draw(entries.size() + " capes - scroll to browse", 20, 323, UiTheme.DIM);
                } else if ("Account".equals(settings.capeSource)) {
                    fonts.regular(10F).draw("Uses your equipped account cape.", 20, 165, UiTheme.MUTED);
                } else if ("None".equals(settings.capeSource)) {
                    fonts.regular(10F).draw("Hides your cape while cosmetics are enabled.", 20, 165, UiTheme.MUTED);
                } else if ("Custom PNG".equals(settings.capeSource)) {
                    fonts.regular(9F).draw("Place the file in config/myah/capes.", 20, 208, UiTheme.MUTED);
                    fonts.regular(9F).draw("64x32 or OptiFine cape atlas; HD supported.", 20, 226, UiTheme.DIM);
                } else if ("Remote Cloak".equals(settings.capeSource)) {
                    fonts.regular(9F).draw("Downloads on demand; cached for 15 minutes.", 20, 208, UiTheme.MUTED);
                    fonts.regular(9F).draw("HTTPS PNG only (GitHub raw links work).", 20, 226, UiTheme.DIM);
                } else if ("OptiFine".equals(settings.capeSource)) {
                    fonts.regular(10F).draw("Design", 20, 130, UiTheme.MUTED);
                }
            }
            for (int index = 0; index < fields.size(); index++) {
                fonts.regular(9F).draw(labels.get(index), 20, 168 + index * 33, UiTheme.MUTED);
                fields.get(index).render(mx, my, partialTicks);
            }
            for (UiComponent control : controls) { control.render(mx, my, partialTicks); }
            String status = error.isEmpty() ? core.cosmetics().status() : error;
            fonts.regular(9F).draw(fit(status, 454), 20, 346, UiTheme.MUTED);
            if (!wingsTab) {
                sources.render(mx, my, partialTicks);
            }
        } finally {
            GlStateManager.popMatrix();
            RenderPrimitives.restoreHudState();
        }
    }

    private void preview(float partialTicks) {
        ResourceLocation texture = core.cosmetics().previewTexture();
        if (texture == null && mc.thePlayer != null && "Account".equals(settings.capeSource)) { texture = mc.thePlayer.getLocationCape(); }
        if (texture != null && !wingsTab) {
            mc.getTextureManager().bindTexture(texture);
            GlStateManager.color(1F, 1F, 1F, 1F);
            GlStateManager.enableBlend();
            Gui.drawScaledCustomSizeModalRect(434, 112, 1F, 1F, 10, 16, 100, 160, 64F, 32F);
            fonts.regular(9F).draw("Cape preview", 445, 297, UiTheme.DIM);
        } else {
            fonts.regular(10F).draw(wingsTab ? "Dragon wings" : "No custom cape", 427, 183, UiTheme.MUTED);
            fonts.regular(9F).draw("Use F5 in a world to view", 416, 206, UiTheme.DIM);
            fonts.regular(9F).draw("your equipped cosmetics.", 416, 223, UiTheme.DIM);
        }
    }

    private boolean apply() {
        try {
            if (wingsTab) {
                String color = CapeImages.color(fields.get(0).getValue());
                float size = Float.parseFloat(fields.get(1).getValue());
                float speed = Float.parseFloat(fields.get(2).getValue());
                if (!Float.isFinite(size) || !Float.isFinite(speed) || size < .5F || size > 1.5F || speed < 0F || speed > 2F) {
                    throw new IllegalArgumentException("Size: 0.5 - 1.5; speed: 0 - 2.");
                }
                settings.wingColor = color;
                settings.wingScale = size;
                settings.wingSpeed = speed;
                settings.wings = true;
            } else if ("Banner".equals(settings.capeSource)) {
                String banner = CapeImages.bannerCode(fields.get(0).getValue());
                String colorTop = CapeImages.color(fields.get(1).getValue());
                String colorBottom = CapeImages.color(fields.get(2).getValue());
                settings.banner = banner;
                settings.colorTop = colorTop;
                settings.colorBottom = colorBottom;
            } else if ("Custom PNG".equals(settings.capeSource)) {
                String file = fields.get(0).getValue().trim();
                MyahConfig.Cosmetics candidate = new MyahConfig.Cosmetics();
                candidate.capeSource = "Custom PNG";
                candidate.customFile = file;
                CapeImages.source(candidate, "");
                settings.customFile = file;
            } else if ("Remote Cloak".equals(settings.capeSource)) {
                settings.remoteCloakUrl = CapeImages.remoteUrl(fields.get(0).getValue());
            } else if ("OptiFine".equals(settings.capeSource) && "Username".equals(settings.optifineStyle)) {
                String name = fields.get(0).getValue().trim();
                if (!name.isEmpty() && !name.matches("[A-Za-z0-9_]{1,16}")) { throw new IllegalArgumentException("Enter a Minecraft username."); }
                settings.optifineUsername = name;
            } else if ("OptiFine".equals(settings.capeSource) && "Custom".equals(settings.optifineStyle)) {
                String[] colors = new String[4];
                for (int index = 0; index < 4; index++) { colors[index] = CapeImages.color(fields.get(index).getValue()); }
                settings.colorTop = colors[0]; settings.colorBottom = colors[1];
                settings.colorText = colors[2]; settings.colorShadow = colors[3];
            }
            settings.enabled = true;
            error = "";
            save();
            if (!wingsTab) { core.cosmetics().reload(); }
            rebuild();
            return true;
        } catch (IllegalArgumentException failure) {
            error = failure instanceof NumberFormatException ? "Enter numeric wing size and speed." : failure.getMessage();
            return false;
        }
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button) {
        int mx = localX(mouseX);
        int my = localY(mouseY);
        if (!wingsTab && sources.mouseClicked(mx, my, button)) { return; }
        for (TextField field : fields) { field.mouseClicked(mx, my, button); }
        if (!wingsTab && "Minecraft".equals(settings.capeSource)) {
            search.mouseClicked(mx, my, button);
            List<CapeCatalog.Entry> entries = filtered();
            clampScroll(entries.size());
            for (int index = 0; index < 7 && scroll + index < entries.size(); index++) {
                if (button == 0 && inside(mx, my, 20, 155 + index * 23, 348, 21)) {
                    settings.minecraftCape = entries.get(scroll + index).id;
                    settings.enabled = true;
                    save();
                    return;
                }
            }
        }
        for (UiComponent control : controls) { if (control.mouseClicked(mx, my, button)) { return; } }
    }

    @Override public void handleMouseInput() throws java.io.IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && !wingsTab && "Minecraft".equals(settings.capeSource)) {
            scroll += wheel < 0 ? 3 : -3;
            clampScroll(filtered().size());
        }
    }

    @Override protected void keyTyped(char character, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) { mc.displayGuiScreen(parent); return; }
        if (keyCode == Keyboard.KEY_RETURN && !fields.isEmpty()) { apply(); return; }
        if (!wingsTab && "Minecraft".equals(settings.capeSource) && search.keyTyped(character, keyCode)) { scroll = 0; return; }
        for (TextField field : fields) { if (field.keyTyped(character, keyCode)) { return; } }
    }

    @Override public boolean doesGuiPauseGame() { return false; }
    private void save() { core.config().saveSoon(); }
    private float uiScale() { return Math.min(1F, Math.min((width - 16F) / 600F, (height - 16F) / 380F)); }
    private float left() { return (width - 600F * uiScale()) / 2F; }
    private float top() { return (height - 380F * uiScale()) / 2F; }
    private int localX(int value) { return (int) ((value - left()) / uiScale()); }
    private int localY(int value) { return (int) ((value - top()) / uiScale()); }
    private void clampScroll(int size) { scroll = Math.max(0, Math.min(scroll, size - 7)); }
    private List<CapeCatalog.Entry> filtered() {
        List<CapeCatalog.Entry> entries = new ArrayList<CapeCatalog.Entry>();
        String query = search.getValue().toLowerCase(Locale.ROOT);
        for (CapeCatalog.Entry entry : CapeCatalog.MINECRAFT) { if (entry.name.toLowerCase(Locale.ROOT).contains(query)) { entries.add(entry); } }
        return entries;
    }
    private String fit(String text, float available) {
        while (!text.isEmpty() && fonts.regular(9F).width(text) > available) { text = text.substring(0, text.length() - 1); }
        return text;
    }
    private static boolean inside(float mx, float my, float x, float y, float width, float height) {
        return mx >= x && mx < x + width && my >= y && my < y + height;
    }
}
