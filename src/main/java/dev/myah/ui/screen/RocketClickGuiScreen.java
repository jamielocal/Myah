package dev.myah.ui.screen;

import dev.myah.MyahMod;
import dev.myah.core.MyahCore;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import dev.myah.ui.clickgui.ClickGuiCatalog;
import dev.myah.ui.clickgui.ClickGuiCategory;
import dev.myah.ui.clickgui.animation.Animation;
import dev.myah.ui.clickgui.animation.Easing;
import dev.myah.ui.clickgui.component.ModuleComponent;
import dev.myah.ui.clickgui.component.SearchBox;
import dev.myah.ui.clickgui.layout.ScrollController;
import dev.myah.ui.clickgui.render.ClickGuiRenderer;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

/** Rocket-inspired two-column ClickGUI, adapted to Myah's Forge 1.8.9 widgets and modules.
 * Visual reference: https://codeberg.org/OpenCryptix/OpenAzelea/src/branch/fixed/src/client/java/xyz/azelea/gui/RocketClickGui.java
 */
public final class RocketClickGuiScreen extends MyahScreen {
    private static final float PANEL_WIDTH = 700F;
    private static final float PANEL_HEIGHT = 460F;
    private static final float SIDEBAR_WIDTH = 142F;
    private static final float HEADER_HEIGHT = 52F;
    private static final float FOOTER_HEIGHT = 25F;
    private static final float PAD = 14F;
    private static final float COLUMN_GAP = 9F;
    private static final float NAV_TOP = 94F;
    private static final float NAV_ROW = 28F;
    private static final float CONTENT_TOP = 98F;
    private static final float CONTENT_BOTTOM = PANEL_HEIGHT - FOOTER_HEIGHT - 9F;

    private final MyahCore core = MyahCore.get();
    private final FontManager fonts = core.fonts();
    private final List<ModuleComponent> modules;
    private final List<ModuleComponent> visible = new ArrayList<ModuleComponent>();
    private final SearchBox search;
    private final ScrollController scroll = new ScrollController();
    private final Animation reveal = new Animation(0F, 230L, Easing.CUBIC_OUT);
    private final Animation navIndicator = new Animation(0F, 170L, Easing.CUBIC_OUT);
    private ClickGuiCategory selected;
    private float scale = 1F;
    private float panelX;
    private float panelY;
    private float visualX;
    private float visualY;
    private float visualScale = 1F;
    private boolean dragging;
    private float dragOffsetX;
    private float dragOffsetY;
    private String lastFilter;
    private boolean closing;

    public RocketClickGuiScreen() {
        modules = ClickGuiCatalog.create(this);
        search = new SearchBox(fonts);
        selected = ClickGuiCategory.from(core.config().get().clickGui.selectedCategory);
        reveal.snap(0F).animateTo(1F);
    }

    @Override public void initGui() {
        super.initGui();
        UiTheme.activate(core.config().get().clickGui.theme);
        Keyboard.enableRepeatEvents(true);
        updateScale();
        placePanel();
        for (ModuleComponent module : modules) {
            module.setExpanded(core.config().get().clickGui.expandedModules.contains(module.id()), false);
        }
        refresh();
    }

    @Override public void updateScreen() {
        search.update();
        super.updateScreen();
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        float fade = reveal.value();
        RenderPrimitives.verticalGradient(0F, 0F, width, height,
            Math.round(0xB0 * fade) << 24 | 0x07080C, Math.round(0xD8 * fade) << 24 | 0x040508);
        RenderPrimitives.verticalGradient(0F, 0F, width, height * .45F,
            Math.round(0x18 * fade) << 24 | UiTheme.ACCENT & 0x00FFFFFF, 0x00000000);
        refresh();
        float opening = reveal.value();
        visualScale = scale * (.96F + .04F * opening);
        visualX = panelX + (PANEL_WIDTH * scale - PANEL_WIDTH * visualScale) / 2F;
        visualY = panelY + (PANEL_HEIGHT * scale - PANEL_HEIGHT * visualScale) / 2F;
        float mx = (mouseX - visualX) / visualScale;
        float my = (mouseY - visualY) / visualScale;

        GL11.glPushMatrix();
        try {
            ClickGuiRenderer.begin(visualX, visualY, visualScale, opening);
            try {
                GL11.glTranslatef(visualX, visualY, 0F);
                GL11.glScalef(visualScale, visualScale, 1F);
                drawPanel(mx, my);
            } finally {
                ClickGuiRenderer.end();
            }
        } finally {
            GL11.glPopMatrix();
            GlStateManager.color(1F, 1F, 1F, 1F);
            RenderPrimitives.restoreHudState();
        }
        if (closing && reveal.finished() && reveal.value() <= .001F) mc.displayGuiScreen(null);
    }

    private void drawPanel(float mouseX, float mouseY) {
        float radius = UiTheme.WINDOW_RADIUS;
        ClickGuiRenderer.shadow(0F, 0F, PANEL_WIDTH, PANEL_HEIGHT, radius);
        ClickGuiRenderer.card(0F, 0F, PANEL_WIDTH, PANEL_HEIGHT, radius, UiTheme.WINDOW, UiTheme.BORDER);
        // Sidebar keeps the window's left corners but meets the content with a straight edge.
        float edge = UiTheme.BORDER_WIDTH;
        ClickGuiRenderer.rounded(edge, edge, SIDEBAR_WIDTH, PANEL_HEIGHT - edge * 2F, radius - edge, UiTheme.SIDEBAR);
        ClickGuiRenderer.rect(SIDEBAR_WIDTH - radius, edge, radius, PANEL_HEIGHT - edge * 2F, UiTheme.SIDEBAR);
        ClickGuiRenderer.rect(SIDEBAR_WIDTH, 0F, 1F, PANEL_HEIGHT, UiTheme.DIVIDER);
        ClickGuiRenderer.rect(SIDEBAR_WIDTH + 1F, HEADER_HEIGHT, PANEL_WIDTH - SIDEBAR_WIDTH - 2F, 1F, UiTheme.DIVIDER);
        drawBrand();
        drawSearch(mouseX, mouseY);
        drawNavigation(mouseX, mouseY);
        drawToolbar(mouseX, mouseY);
        drawModules(mouseX, mouseY);
        drawFooter();
    }

    private static final net.minecraft.util.ResourceLocation LOGO =
        new net.minecraft.util.ResourceLocation("myah", "textures/gui/brand.png");

    private void drawBrand() {
        float size = 28F;
        float logoX = 16F;
        float logoY = (HEADER_HEIGHT - size) / 2F;
        ClickGuiRenderer.rounded(logoX - 1F, logoY - 1F, size + 2F, size + 2F, size / 2F + 1F, UiTheme.BORDER);
        RenderPrimitives.roundedImage(LOGO, logoX, logoY, size, size, size / 2F, ClickGuiRenderer.currentOpacity());
        QuicksandFontRenderer name = fonts.medium(13F);
        QuicksandFontRenderer meta = fonts.regular(7.5F);
        float textX = logoX + size + 9F;
        ClickGuiRenderer.text(name, "myah", textX, logoY + 1F, UiTheme.TEXT);
        String build = MyahMod.VERSION.replace(" (beta)", "");
        ClickGuiRenderer.text(meta, build, textX, logoY + size - meta.height() + 1F, UiTheme.DIM);
    }

    private void drawSearch(float mouseX, float mouseY) {
        search.bounds(SIDEBAR_WIDTH + PAD, 13F, PANEL_WIDTH - SIDEBAR_WIDTH - PAD * 2F, 26F);
        search.render(mouseX, mouseY);
    }

    private void drawNavigation(float mouseX, float mouseY) {
        ClickGuiCategory[] nav = categories();
        navIndicator.animateTo(navY(selected));
        float rowX = 10F;
        float rowWidth = SIDEBAR_WIDTH - 20F;
        ClickGuiRenderer.rounded(rowX, navIndicator.value(), rowWidth, NAV_ROW, 6F, UiTheme.SELECTED);
        // A hairline separates feature categories from client categories.
        ClickGuiRenderer.rect(rowX + 8F, NAV_TOP + NAV_ROW * 4.5F, rowWidth - 16F, 1F, UiTheme.DIVIDER);
        for (ClickGuiCategory category : nav) {
            float y = navY(category);
            boolean active = category == selected;
            boolean hovered = inside(mouseX, mouseY, rowX, y, rowWidth, NAV_ROW);
            if (hovered && !active) ClickGuiRenderer.rounded(rowX, y, rowWidth, NAV_ROW, 6F, UiTheme.HOVER);
            String label = category == ClickGuiCategory.ALL ? "All modules" : category.title();
            QuicksandFontRenderer navFont = active ? fonts.medium(9.5F) : fonts.regular(9.5F);
            ClickGuiRenderer.text(navFont, label, rowX + 10F, y + NAV_ROW / 2F - navFont.opticalCenterY("Ag"),
                active || hovered ? UiTheme.TEXT : UiTheme.MUTED);
            if (active) ClickGuiRenderer.rounded(rowX + rowWidth - 12F, y + NAV_ROW / 2F - 2F, 4F, 4F, 2F, UiTheme.ACCENT);
        }
    }

    private void drawToolbar(float mouseX, float mouseY) {
        String query = normalizedQuery();
        String title = query.isEmpty() ? selected.title() : "Results for \u201c" + search.text().trim() + "\u201d";
        QuicksandFontRenderer titleFont = fonts.medium(14F);
        boolean overview = query.isEmpty() && selected == ClickGuiCategory.OVERVIEW;
        float titleY = overview ? 65F : 58F;
        ClickGuiRenderer.text(titleFont, title, SIDEBAR_WIDTH + PAD, titleY, UiTheme.TEXT);
        if (overview) return;
        String count = visible.size() + (visible.size() == 1 ? " module" : " modules");
        ClickGuiRenderer.text(fonts.regular(8.5F), count, SIDEBAR_WIDTH + PAD, 78F, UiTheme.DIM);
        String action = anyExpanded() ? "Collapse all" : "Expand all";
        QuicksandFontRenderer actionFont = fonts.regular(8.5F);
        float actionWidth = actionFont.width(action) + 18F;
        float actionX = PANEL_WIDTH - PAD - actionWidth;
        boolean hovered = inside(mouseX, mouseY, actionX, 58F, actionWidth, 22F);
        if (hovered) ClickGuiRenderer.rounded(actionX, 58F, actionWidth, 22F, 6F, UiTheme.HOVER);
        ClickGuiRenderer.text(actionFont, action, actionX + 9F, 69F - actionFont.opticalCenterY("Ag"),
            hovered ? UiTheme.TEXT : UiTheme.MUTED);
    }

    private void drawModules(float mouseX, float mouseY) {
        float contentX = SIDEBAR_WIDTH + PAD;
        float contentY = CONTENT_TOP;
        float contentWidth = PANEL_WIDTH - contentX - PAD;
        float viewportHeight = CONTENT_BOTTOM - CONTENT_TOP;
        if (normalizedQuery().isEmpty() && selected == ClickGuiCategory.OVERVIEW) {
            scroll.reset();
            drawOverview(contentX, contentY, contentWidth);
            return;
        }
        float columnWidth = (contentWidth - COLUMN_GAP) / 2F;
        float[] columnY = new float[] {contentY, contentY};
        positions.clear();
        List<ModuleComponent> left = new ArrayList<ModuleComponent>();
        List<ModuleComponent> right = new ArrayList<ModuleComponent>();
        for (ModuleComponent module : visible) {
            int column = columnY[0] <= columnY[1] ? 0 : 1;
            float x = contentX + column * (columnWidth + COLUMN_GAP);
            float y = columnY[column];
            positions.put(module, y);
            module.bounds(x, y, columnWidth);
            float height = module.height();
            columnY[column] += height + 8F;
            (column == 0 ? left : right).add(module);
        }
        float contentHeight = Math.max(columnY[0], columnY[1]) - contentY;
        if (contentHeight > 0F) contentHeight -= 8F;
        float offset = scroll.update(contentHeight, viewportHeight);
        GL11.glPushMatrix();
        try {
            ClickGuiRenderer.pushScissor(contentX, contentY, contentWidth, viewportHeight);
            for (ModuleComponent module : left) {
                float y = moduleY(module) - offset;
                module.bounds(contentX, y, columnWidth);
                if (y + module.height() >= contentY && y <= contentY + viewportHeight) module.render(mouseX, mouseY);
            }
            for (ModuleComponent module : right) {
                float y = moduleY(module) - offset;
                module.bounds(contentX + columnWidth + COLUMN_GAP, y, columnWidth);
                if (y + module.height() >= contentY && y <= contentY + viewportHeight) module.render(mouseX, mouseY);
            }
            ClickGuiRenderer.popScissor();
        } finally {
            GL11.glPopMatrix();
        }
        if (visible.isEmpty()) {
            String empty = "No modules match this search.";
            ClickGuiRenderer.text(fonts.regular(9F), empty,
                contentX + (contentWidth - fonts.regular(9F).width(empty)) / 2F, contentY + 28F, UiTheme.DIM);
        }
        if (scroll.maximum() > .5F) {
            float trackX = PANEL_WIDTH - 7F;
            float thumbHeight = Math.max(22F, viewportHeight * viewportHeight / (contentHeight + viewportHeight));
            float thumbY = contentY + (viewportHeight - thumbHeight) * scroll.offset() / scroll.maximum();
            ClickGuiRenderer.rounded(trackX - .5F, contentY, 3F, viewportHeight, 1.5F, UiTheme.ELEVATED);
            ClickGuiRenderer.rounded(trackX - .5F, thumbY, 3F, thumbHeight, 1.5F, UiTheme.DISABLED);
        }
    }

    private void drawOverview(float x, float y, float width) {
        String user = core.users().isSignedIn() ? core.config().get().users.username : "Guest";
        String[][] rows = {
            {"Client", dev.myah.core.ClientIdentity.current()},
            {"Tracked players", Integer.toString(core.players().size())},
            {"Hypixel stats", core.hypixel().getStatus().name()},
            {"Urchin tags", core.urchin().getStatus().name()},
            {"Myah account", user},
        };
        float rowHeight = 34F;
        float height = rowHeight * rows.length;
        ClickGuiRenderer.card(x, y, width, height, 8F, UiTheme.PANEL, UiTheme.BORDER);
        QuicksandFontRenderer label = fonts.regular(9.5F);
        QuicksandFontRenderer value = fonts.medium(9.5F);
        for (int i = 0; i < rows.length; i++) {
            float rowY = y + i * rowHeight;
            float center = rowY + rowHeight / 2F;
            if (i > 0) ClickGuiRenderer.rect(x + 14F, rowY, width - 28F, 1F, UiTheme.DIVIDER);
            ClickGuiRenderer.text(label, rows[i][0], x + 14F, center - label.opticalCenterY("Ag"), UiTheme.MUTED);
            String shown = prettyStatus(rows[i][1]);
            ClickGuiRenderer.text(value, shown, x + width - 14F - value.width(shown),
                center - value.opticalCenterY("Ag"), statusTone(rows[i][1]));
        }
    }

    /** Title-cases enum-like status names, leaving numbers and usernames alone. */
    private static String prettyStatus(String value) {
        if (value == null || value.isEmpty()) return "-";
        if (!value.equals(value.toUpperCase(Locale.ROOT)) || value.matches("\\d+")) return value;
        String spaced = value.replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }

    /** Plain text for normal values; colour is reserved for states that need attention. */
    private static int statusTone(String value) {
        String v = value == null ? "" : value.toUpperCase(Locale.ROOT);
        if (v.contains("DISABLED")) return UiTheme.DIM;
        if (v.contains("ERROR") || v.contains("FAIL") || v.contains("INVALID")
            || v.contains("UNAVAILABLE") || v.contains("RATE_LIMITED")) return 0xFFF2706B;
        if (v.contains("UNCONFIGURED") || v.contains("VALIDATING") || v.equals("GUEST")) return 0xFFE8B45A;
        return UiTheme.TEXT;
    }

    private final java.util.Map<ModuleComponent, Float> positions = new java.util.IdentityHashMap<ModuleComponent, Float>();

    private float moduleY(ModuleComponent module) { return positions.containsKey(module) ? positions.get(module) : CONTENT_TOP; }

    private void drawFooter() {
        QuicksandFontRenderer font = fonts.regular(8F);
        float textY = PANEL_HEIGHT - FOOTER_HEIGHT / 2F - font.opticalCenterY("Ag");
        String username = core.users().isSignedIn() ? core.config().get().users.username : "Guest";
        ClickGuiRenderer.text(font, "Signed in as " + username, SIDEBAR_WIDTH + PAD, textY, UiTheme.DIM);
        String hint = "Right-click a module for its settings";
        ClickGuiRenderer.text(font, hint, PANEL_WIDTH - PAD - font.width(hint), textY, UiTheme.DIM);
    }

    private void refresh() {
        String query = normalizedQuery();
        String fingerprint = selected.name() + '\u0000' + query;
        if (fingerprint.equals(lastFilter)) return;
        lastFilter = fingerprint;
        visible.clear();
        for (ModuleComponent module : modules) {
            if (!query.isEmpty() ? module.matches(query) : selected.accepts(module.category())) visible.add(module);
        }
        scroll.reset();
    }

    private String normalizedQuery() { return search.text().trim().toLowerCase(Locale.ROOT); }

    private boolean anyExpanded() {
        for (ModuleComponent module : visible) if (module.expanded()) return true;
        return false;
    }

    private void toggleAll() {
        boolean collapse = anyExpanded();
        for (ModuleComponent module : visible) {
            module.setExpanded(!collapse, true);
            core.config().get().clickGui.expandedModules.remove(module.id());
            if (!collapse && module.expanded()) core.config().get().clickGui.expandedModules.add(module.id());
        }
        core.config().saveSoon();
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
        if (closing) return;
        float x = localX(mouseX);
        float y = localY(mouseY);
        if (button == 0 && y < HEADER_HEIGHT && x < SIDEBAR_WIDTH) {
            dragging = true;
            dragOffsetX = x;
            dragOffsetY = y;
            return;
        }
        for (int i = visible.size() - 1; i >= 0; i--) {
            if (visible.get(i).capturedMouseClicked(x, y, button)) return;
        }
        if (search.mouseClicked(x, y, button)) return;
        if (button == 0) {
            ClickGuiCategory[] nav = categories();
            for (int i = 0; i < nav.length; i++) {
                if (inside(x, y, 9F, navY(nav[i]), SIDEBAR_WIDTH - 18F, NAV_ROW)) {
                    selected = nav[i];
                    core.config().get().clickGui.selectedCategory = selected.title();
                    core.config().saveSoon();
                    refresh();
                    return;
                }
            }
            String action = anyExpanded() ? "Collapse all" : "Expand all";
            float actionWidth = fonts.regular(8F).width(action) + 18F;
            boolean overview = normalizedQuery().isEmpty() && selected == ClickGuiCategory.OVERVIEW;
            if (!overview && inside(x, y, PANEL_WIDTH - PAD - actionWidth, 58F, actionWidth, 22F)) {
                toggleAll();
                return;
            }
            if (inside(x, y, SIDEBAR_WIDTH + PAD, CONTENT_TOP, PANEL_WIDTH - SIDEBAR_WIDTH - PAD * 2F,
                CONTENT_BOTTOM - CONTENT_TOP)) {
                for (int i = visible.size() - 1; i >= 0; i--) if (visible.get(i).mouseClicked(x, y, button)) return;
            }
        } else if (button == 1) {
            for (int i = visible.size() - 1; i >= 0; i--) if (visible.get(i).mouseClicked(x, y, button)) return;
        }
    }

    @Override protected void mouseClickMove(int mouseX, int mouseY, int button, long elapsed) {
        if (!dragging || button != 0) return;
        panelX = Math.max(0F, Math.min(width - PANEL_WIDTH * scale, mouseX - dragOffsetX * scale));
        panelY = Math.max(0F, Math.min(height - PANEL_HEIGHT * scale, mouseY - dragOffsetY * scale));
        core.config().get().clickGui.centerX = (panelX + PANEL_WIDTH * scale / 2F) / width;
        core.config().get().clickGui.centerY = (panelY + PANEL_HEIGHT * scale / 2F) / height;
        core.config().saveSoon();
    }

    @Override protected void mouseReleased(int mouseX, int mouseY, int button) {
        if (button == 0) dragging = false;
        for (ModuleComponent module : modules) module.mouseReleased(button);
    }

    @Override public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0 || closing) return;
        float mouseX = Mouse.getEventX() * width / (float) mc.displayWidth;
        float mouseY = height - Mouse.getEventY() * height / (float) mc.displayHeight - 1F;
        float x = localX(mouseX);
        float y = localY(mouseY);
        if (inside(x, y, SIDEBAR_WIDTH, CONTENT_TOP, PANEL_WIDTH - SIDEBAR_WIDTH,
            CONTENT_BOTTOM - CONTENT_TOP)) scroll.wheel(wheel);
    }

    @Override protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (closing) return;
        for (int i = modules.size() - 1; i >= 0; i--) if (modules.get(i).keyTyped(typedChar, keyCode)) return;
        if (keyCode == Keyboard.KEY_F && (Keyboard.isKeyDown(Keyboard.KEY_LCONTROL)
            || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL))) { search.focus(); return; }
        if (search.keyTyped(typedChar, keyCode)) { refresh(); return; }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            closing = true;
            reveal.animateTo(0F);
            for (ModuleComponent module : modules) module.cancelCapture();
        }
    }

    @Override public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        for (ModuleComponent module : modules) module.cancelCapture();
        UiTheme.activate(core.config().get().clickGui.theme);
        super.onGuiClosed();
    }

    @Override public boolean doesGuiPauseGame() { return false; }

    private void updateScale() {
        scale = Math.min(1F, Math.min(Math.max(1F, width - 24F) / PANEL_WIDTH,
            Math.max(1F, height - 24F) / PANEL_HEIGHT));
    }

    private void placePanel() {
        float centerX = core.config().get().clickGui.centerX;
        float centerY = core.config().get().clickGui.centerY;
        if (centerX < 0F) centerX = .5F;
        if (centerY < 0F) centerY = .5F;
        panelX = Math.max(0F, Math.min(width - PANEL_WIDTH * scale, centerX * width - PANEL_WIDTH * scale / 2F));
        panelY = Math.max(0F, Math.min(height - PANEL_HEIGHT * scale, centerY * height - PANEL_HEIGHT * scale / 2F));
    }

    private float localX(float screenX) { return (screenX - visualX) / visualScale; }
    private float localY(float screenY) { return (screenY - visualY) / visualScale; }
    private static boolean inside(float px, float py, float x, float y, float width, float height) {
        return px >= x && px <= x + width && py >= y && py <= y + height;
    }

    private static ClickGuiCategory[] categories() {
        return new ClickGuiCategory[] {ClickGuiCategory.ALL, ClickGuiCategory.OVERVIEW,
            ClickGuiCategory.GAME, ClickGuiCategory.INTEGRATIONS, ClickGuiCategory.CLIENT, ClickGuiCategory.SETTINGS};
    }

    private static float navY(ClickGuiCategory category) {
        switch (category) {
            case ALL: return NAV_TOP;
            case OVERVIEW: return NAV_TOP + NAV_ROW;
            case GAME: return NAV_TOP + NAV_ROW * 2F;
            case INTEGRATIONS: return NAV_TOP + NAV_ROW * 3F;
            case CLIENT: return NAV_TOP + NAV_ROW * 5F;
            case SETTINGS: return NAV_TOP + NAV_ROW * 6F;
            default: return NAV_TOP;
        }
    }
}
