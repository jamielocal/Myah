package dev.myah.ui.screen;

import dev.myah.MyahMod;
import dev.myah.core.MyahCore;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import dev.myah.ui.clickgui.ClickGuiCatalog;
import dev.myah.ui.clickgui.ClickGuiCategory;
import dev.myah.ui.clickgui.ClickGuiSection;
import dev.myah.ui.clickgui.animation.Animation;
import dev.myah.ui.clickgui.animation.Easing;
import dev.myah.ui.clickgui.component.CategoryCard;
import dev.myah.ui.clickgui.component.IconRail;
import dev.myah.ui.clickgui.component.ModuleComponent;
import dev.myah.ui.clickgui.component.SearchBox;
import dev.myah.ui.clickgui.layout.ScrollController;
import dev.myah.ui.clickgui.render.ClickGuiRenderer;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

/** Rail, page header, and two card body holding the categories and their modules. */
public final class MyahClickGui extends MyahScreen {
    private static final ResourceLocation CORNER_ART = new ResourceLocation("myah", "textures/gui/truepeakart.png");
    private static final ResourceLocation BACK_ARROW = new ResourceLocation("myah", "textures/gui/arrow_back.png");
    private static final float PANEL_X = IconRail.WIDTH + IconRail.GAP;
    private static final float PANEL_WIDTH = 700F;
    private static final float WINDOW_WIDTH = PANEL_X + PANEL_WIDTH;
    private static final float WINDOW_HEIGHT = 460F;
    private static final float HEADER_HEIGHT = 54F;
    private static final float SUBHEADER_HEIGHT = 48F;
    private static final float BODY_Y = HEADER_HEIGHT + SUBHEADER_HEIGHT;
    private static final float STATUS_STRIP_HEIGHT = 26F;
    private static final float BODY_HEIGHT = WINDOW_HEIGHT - BODY_Y - STATUS_STRIP_HEIGHT;
    private static final float CARD_INSET = 20F;
    private static final float CARD_GAP = 12F;
    private static final float LIST_TOP = 48F;
    private static final float LIST_INSET = 12F;
    private static final float SEARCH_WIDTH = 200F;
    private static final float SEARCH_HEIGHT = 26F;
    private final MyahCore core = MyahCore.get();
    private final FontManager fonts = core.fonts();
    private final Animation visibility = new Animation(0F, 230L, Easing.CUBIC_OUT);
    private final Animation contentTransition = new Animation(1F, 170L, Easing.CUBIC_OUT);
    private final Animation actionHover = new Animation(0F, 110L, Easing.CUBIC_OUT);
    private final Animation backHover = new Animation(0F, 110L, Easing.CUBIC_OUT);
    private final ScrollController scroll = new ScrollController();
    private final List<ModuleComponent> visibleModules = new ArrayList<ModuleComponent>();
    private List<ModuleComponent> modules;
    private IconRail rail;
    private CategoryCard categoryCard;
    private SearchBox search;
    private ClickGuiSection section = ClickGuiSection.MODULES;
    private ClickGuiCategory selected = ClickGuiCategory.ALL;
    private ClickGuiCategory lastModuleCategory = ClickGuiCategory.ALL;
    private String lastQuery;
    private float fitScale = 1F;
    private float windowX;
    private float windowY;
    private float visualX;
    private float visualY;
    private float visualScale = 1F;
    private boolean closing;

    @Override public void initGui() {
        super.initGui();
        UiTheme.activate(core.config().get().clickGui.theme);
        Keyboard.enableRepeatEvents(true);
        if (rail == null) rail = new IconRail(fonts);
        if (categoryCard == null) categoryCard = new CategoryCard(fonts);
        if (search == null) search = new SearchBox(fonts);
        rail.layout(WINDOW_HEIGHT);
        selected = ClickGuiCategory.from(core.config().get().clickGui.selectedCategory);
        section = ClickGuiSection.of(selected);
        if (section == ClickGuiSection.MODULES) lastModuleCategory = selected;
        if (modules == null) {
            modules = ClickGuiCatalog.create(this);
            for (ModuleComponent module : modules) {
                module.setExpanded(core.config().get().clickGui.expandedModules.contains(module.id()), false);
            }
        }
        updateFitScale();
        centerWindow();
        closing = false;
        visibility.snap(0F).animateTo(1F);
        contentTransition.snap(1F);
        categoryCard.resetIndicator();
        lastQuery = null;
        refreshVisible();
    }

    @Override public void updateScreen() {
        search.update();
        super.updateScreen();
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        dev.myah.render.RenderPrimitives.verticalGradient(0F, 0F, width, height, 0xB007080C, 0xD8040508);
        refreshVisible();
        float progress = visibility.value();
        float openingScale = .96F + .04F * progress;
        visualScale = fitScale * openingScale;
        float finalWidth = WINDOW_WIDTH * fitScale;
        float finalHeight = WINDOW_HEIGHT * fitScale;
        visualX = windowX + (finalWidth - WINDOW_WIDTH * visualScale) / 2F;
        visualY = windowY + (finalHeight - WINDOW_HEIGHT * visualScale) / 2F;
        float localMouseX = (mouseX - visualX) / visualScale;
        float localMouseY = (mouseY - visualY) / visualScale;

        GL11.glPushMatrix();
        try {
            ClickGuiRenderer.begin(visualX, visualY, visualScale, progress);
            try {
                GL11.glTranslatef(visualX, visualY, 0F);
                GL11.glScalef(visualScale, visualScale, 1F);
                renderWindow(localMouseX, localMouseY);
            } finally {
                ClickGuiRenderer.end();
            }
        } finally {
            GL11.glPopMatrix();
            GlStateManager.color(1F, 1F, 1F, 1F);
            RenderPrimitives.restoreHudState();
        }

        if (core.config().get().developer.showMouse) {
            fonts.regular(9F).draw(mouseX + ", " + mouseY, mouseX + 8F, mouseY + 8F, UiTheme.TEXT);
        }
        if (closing && visibility.finished() && visibility.value() <= .001F) mc.displayGuiScreen(null);
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
        if (closing) return;
        float localX = localX(mouseX);
        float localY = localY(mouseY);

        for (int index = modules.size() - 1; index >= 0; index--) {
            if (modules.get(index).capturedMouseClicked(localX, localY, button)) return;
        }
        if (search.mouseClicked(localX, localY, button)) return;

        if (inside(localX, localY, listX(), listY(), listWidth(), listHeight()) && !showsOverview()) {
            for (int index = visibleModules.size() - 1; index >= 0; index--) {
                if (visibleModules.get(index).mouseClicked(localX, localY, button)) return;
            }
        }

        if (button != 0) return;
        ClickGuiSection railSection = rail.sectionAt(localX, localY);
        if (railSection != null) {
            selectSection(railSection);
            return;
        }
        ClickGuiCategory category = categoryCard.categoryAt(section, localX, localY);
        if (category != null) {
            search.clear();
            select(category);
            return;
        }
        if (canGoBack() && inside(localX, localY, PANEL_X + 12F, HEADER_HEIGHT + 12F, 26F, 24F)) {
            goBack();
            return;
        }
        if (inside(localX, localY, actionX(), HEADER_HEIGHT + 13F, actionWidth(), 22F)) toggleAllExpansion();
    }

    @Override protected void mouseReleased(int mouseX, int mouseY, int button) {
        for (ModuleComponent module : modules) module.mouseReleased(button);
    }

    @Override public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0 || closing) return;
        float mouseX = Mouse.getEventX() * width / (float) mc.displayWidth;
        float mouseY = height - Mouse.getEventY() * height / (float) mc.displayHeight - 1F;
        float localX = localX(mouseX);
        float localY = localY(mouseY);
        if (inside(localX, localY, listX(), listY(), listWidth(), listHeight())) scroll.wheel(wheel);
    }

    @Override protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (closing) return;
        for (int index = modules.size() - 1; index >= 0; index--) {
            if (modules.get(index).keyTyped(typedChar, keyCode)) return;
        }
        if (keyCode == Keyboard.KEY_F && (Keyboard.isKeyDown(Keyboard.KEY_LCONTROL)
            || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL))) {
            search.focus();
            return;
        }
        if (search.keyTyped(typedChar, keyCode)) {
            refreshVisible();
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE) beginClose();
    }

    @Override public void onGuiClosed() {
        UiTheme.activate(core.config().get().clickGui.theme);
        Keyboard.enableRepeatEvents(false);
        if (modules != null) for (ModuleComponent module : modules) module.cancelCapture();
        super.onGuiClosed();
    }

    @Override public boolean doesGuiPauseGame() { return false; }

    private void renderWindow(float mouseX, float mouseY) {
        ClickGuiRenderer.shadow(PANEL_X, 0F, PANEL_WIDTH, WINDOW_HEIGHT, UiTheme.WINDOW_RADIUS);
        ClickGuiRenderer.card(PANEL_X, 0F, PANEL_WIDTH, WINDOW_HEIGHT, UiTheme.WINDOW_RADIUS,
            UiTheme.WINDOW, UiTheme.BORDER);
        rail.render(section, mouseX, mouseY);
        renderHeader(mouseX, mouseY);
        renderSubheader(mouseX, mouseY);

        contentTransition.animateTo(1F);
        float transition = contentTransition.value();
        float offsetX = (1F - transition) * 5F;
        ClickGuiRenderer.pushOpacity(transition);
        try {
            categoryCard.bounds(PANEL_X + CARD_INSET, BODY_Y, BODY_HEIGHT);
            categoryCard.render(section, selected, mouseX, mouseY);
            renderContentCard(mouseX, mouseY, offsetX);
        } finally {
            ClickGuiRenderer.popOpacity();
        }
        renderStatusStrip();
        renderCornerArtwork();
        renderBackArrow(mouseX, mouseY);
    }

    private void renderHeader(float mouseX, float mouseY) {
        QuicksandFontRenderer titleFont = fonts.medium(15F);
        QuicksandFontRenderer captionFont = fonts.regular(9F);
        float titleX = PANEL_X + CARD_INSET;
        float titleY = 19F;
        ClickGuiRenderer.text(titleFont, section.title(), titleX, titleY, UiTheme.TEXT);
        float separatorX = titleX + titleFont.width(section.title()) + 9F;
        ClickGuiRenderer.rect(separatorX, titleY + 2F, 1F, titleFont.height() - 4F, UiTheme.DIVIDER);
        ClickGuiRenderer.text(captionFont, section.caption(), separatorX + 9F,
            titleY + titleFont.height() - captionFont.height(), UiTheme.DIM);

        search.bounds(PANEL_X + PANEL_WIDTH - CARD_INSET - SEARCH_WIDTH, (HEADER_HEIGHT - SEARCH_HEIGHT) / 2F,
            SEARCH_WIDTH, SEARCH_HEIGHT);
        search.render(mouseX, mouseY);
        ClickGuiRenderer.rect(PANEL_X + 1F, HEADER_HEIGHT, PANEL_WIDTH - 2F, 1F, UiTheme.DIVIDER);
    }

    private void renderSubheader(float mouseX, float mouseY) {
        QuicksandFontRenderer pageFont = fonts.medium(15F);
        ClickGuiRenderer.text(pageFont, pageTitle(), PANEL_X + 42F,
            HEADER_HEIGHT + (SUBHEADER_HEIGHT - pageFont.height()) / 2F, UiTheme.TEXT);

        QuicksandFontRenderer actionFont = fonts.regular(9F);
        String label = actionLabel();
        boolean actionHovered = inside(mouseX, mouseY, actionX(), HEADER_HEIGHT + 13F, actionWidth(), 22F);
        actionHover.animateTo(actionHovered ? 1F : 0F);
        int tint = ClickGuiRenderer.mix(UiTheme.MUTED, UiTheme.ACCENT, .55F + actionHover.value() * .45F);
        ClickGuiRenderer.card(actionX(), HEADER_HEIGHT + 13F, actionWidth(), 22F, 11F,
            ClickGuiRenderer.mix(UiTheme.WINDOW, UiTheme.ELEVATED, actionHover.value()), tint);
        ClickGuiRenderer.text(actionFont, label, actionX() + (actionWidth() - actionFont.width(label)) / 2F,
            HEADER_HEIGHT + 13F + (22F - actionFont.height()) / 2F, tint);
    }

    private void renderContentCard(float mouseX, float mouseY, float offsetX) {
        float cardX = contentCardX();
        float cardWidth = contentCardWidth();
        ClickGuiRenderer.card(cardX, BODY_Y, cardWidth, BODY_HEIGHT, 6F, UiTheme.PANEL, UiTheme.BORDER);

        QuicksandFontRenderer headingFont = fonts.medium(13F);
        String heading = contentHeading();
        ClickGuiRenderer.rounded(cardX + 16F, BODY_Y + 14F, 2.5F, 14F, 1.25F, UiTheme.ACCENT);
        ClickGuiRenderer.text(headingFont, heading, cardX + 27F + offsetX, BODY_Y + 14F, UiTheme.TEXT);
        ClickGuiRenderer.rect(cardX + 16F, BODY_Y + 38F, cardWidth - 32F, 1F, UiTheme.DIVIDER);

        ClickGuiRenderer.pushScissor(listX(), listY(), listWidth(), listHeight());
        try {
            if (showsOverview()) renderOverview(offsetX);
            else renderModules(mouseX, mouseY, offsetX);
        } finally {
            ClickGuiRenderer.popScissor();
        }
        if (!showsOverview()) renderScrollbar();
    }

    private void renderCornerArtwork() {
        if (!core.config().get().clickGui.showArtwork || section.categories().length == 0) return;
        int artHeight = 86;
        int artWidth = Math.round(artHeight * 401F / 577F);
        int artX = Math.round(PANEL_X + CARD_INSET + (CategoryCard.WIDTH - artWidth) / 2F);
        int artY = Math.round(BODY_Y + BODY_HEIGHT - artHeight - 14F);
        mc.getTextureManager().bindTexture(CORNER_ART);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(1F, 1F, 1F, visibility.value() * .5F);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        drawModalRectWithCustomSizedTexture(artX, artY, 0F, 0F, artWidth, artHeight, 401F, 577F);
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    /** Version and service latency, pinned inside the panel below the body cards. */
    private void renderStatusStrip() {
        QuicksandFontRenderer font = fonts.regular(8F);
        String username = core.users().isSignedIn() ? core.config().get().users.username : "Guest";
        String identity = "myah-" + MyahMod.VERSION + " (" + username + " | " + core.users().role() + ')';
        long latency = core.users().serviceLatencyMs();
        String ping = latency < 0L ? "myah: -- ms" : "myah: " + latency + " ms";
        float textY = WINDOW_HEIGHT - STATUS_STRIP_HEIGHT / 2F - font.height() / 2F;
        ClickGuiRenderer.rect(PANEL_X + CARD_INSET, WINDOW_HEIGHT - STATUS_STRIP_HEIGHT,
            PANEL_WIDTH - CARD_INSET * 2F, 1F, UiTheme.DIVIDER);
        ClickGuiRenderer.text(font, identity, PANEL_X + CARD_INSET, textY, UiTheme.DIM);
        ClickGuiRenderer.text(font, ping, PANEL_X + PANEL_WIDTH - CARD_INSET - font.width(ping), textY, UiTheme.DIM);
    }

    private void renderBackArrow(float mouseX, float mouseY) {
        boolean enabled = canGoBack();
        backHover.animateTo(enabled && inside(mouseX, mouseY, PANEL_X + 12F, HEADER_HEIGHT + 12F, 26F, 24F) ? 1F : 0F);
        int tint = enabled
            ? ClickGuiRenderer.mix(UiTheme.MUTED, UiTheme.TEXT, backHover.value())
            : UiTheme.DISABLED;
        int size = 13;
        mc.getTextureManager().bindTexture(BACK_ARROW);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color((tint >> 16 & 255) / 255F, (tint >> 8 & 255) / 255F, (tint & 255) / 255F,
            visibility.value());
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        drawModalRectWithCustomSizedTexture(Math.round(PANEL_X + 25F - size / 2F),
            Math.round(HEADER_HEIGHT + 24F - size / 2F), 0F, 0F, size, size, size, size);
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    private void renderModules(float mouseX, float mouseY, float offsetX) {
        float contentHeight = 0F;
        for (ModuleComponent module : visibleModules) contentHeight += module.height() + ModuleComponent.GAP;
        if (!visibleModules.isEmpty()) contentHeight -= ModuleComponent.GAP;
        float viewportHeight = listHeight();
        float scrollOffset = scroll.update(contentHeight, viewportHeight);
        float moduleY = listY() - scrollOffset;
        for (ModuleComponent module : visibleModules) {
            float moduleHeight = module.height();
            module.bounds(listX() + offsetX, moduleY, listWidth());
            if (moduleY + moduleHeight >= listY() && moduleY <= listY() + viewportHeight) {
                module.render(mouseX, mouseY);
            }
            moduleY += moduleHeight + ModuleComponent.GAP;
        }
        if (visibleModules.isEmpty()) {
            QuicksandFontRenderer emptyFont = fonts.regular(10F);
            String empty = "No modules match this search.";
            ClickGuiRenderer.text(emptyFont, empty, listX() + (listWidth() - emptyFont.width(empty)) / 2F,
                listY() + 42F, UiTheme.DIM);
        }
    }

    private void renderScrollbar() {
        float contentHeight = scroll.maximum() + listHeight();
        if (scroll.maximum() <= .5F) return;
        float viewportHeight = listHeight();
        float trackX = contentCardX() + contentCardWidth() - 8F;
        float thumbHeight = Math.min(viewportHeight, Math.max(24F, viewportHeight * viewportHeight / contentHeight));
        float travel = viewportHeight - thumbHeight;
        float thumbY = listY() + travel * scroll.offset() / scroll.maximum();
        ClickGuiRenderer.rounded(trackX, listY(), 3F, viewportHeight, 1.5F, UiTheme.ELEVATED);
        ClickGuiRenderer.rounded(trackX, thumbY, 3F, thumbHeight, 1.5F, UiTheme.DISABLED);
    }

    private void renderOverview(float offsetX) {
        float gap = 10F;
        float cardWidth = (listWidth() - gap) / 2F;
        float left = listX() + offsetX;
        float right = left + cardWidth + gap;
        statusCard(left, listY(), cardWidth, "TRACKED PLAYERS",
            Integer.toString(core.players().size()), "Visible session models");
        statusCard(right, listY(), cardWidth, "HYPIXEL",
            core.hypixel().getStatus().name(), "Official statistics provider");
        statusCard(left, listY() + 82F, cardWidth, "URCHIN",
            core.urchin().getStatus().name(), "Optional player tags");
        statusCard(right, listY() + 82F, cardWidth, "MYAH USER",
            core.users().isSignedIn() ? core.config().get().users.username : "GUEST", "Optional account presence");
        statusCard(left, listY() + 164F, cardWidth, "CLIENT",
            dev.myah.core.ClientIdentity.current(), "Currently running client");
        QuicksandFontRenderer hint = fonts.regular(9F);
        ClickGuiRenderer.text(hint, "Select a category or press Ctrl+F to find a module.",
            left, listY() + 260F, UiTheme.DIM);
    }

    private void statusCard(float x, float y, float width, String label, String value, String detail) {
        ClickGuiRenderer.card(x, y, width, 72F, 5F, UiTheme.ELEVATED,
            ClickGuiRenderer.mix(UiTheme.PANEL, UiTheme.BORDER, .75F));
        ClickGuiRenderer.text(fonts.medium(8F), label, x + 14F, y + 12F, UiTheme.DIM);
        ClickGuiRenderer.text(fonts.medium(12F), value, x + 14F, y + 30F, UiTheme.TEXT);
        ClickGuiRenderer.text(fonts.regular(8F), detail, x + 14F, y + 52F, UiTheme.MUTED);
    }

    private void refreshVisible() {
        String query = normalizedQuery();
        String state = section.name() + '\u0000' + selected.name() + '\u0000' + query;
        if (state.equals(lastQuery)) return;
        boolean animate = lastQuery != null;
        boolean changed = animate && !lastQuery.equals(state);
        lastQuery = state;
        visibleModules.clear();
        for (ModuleComponent module : modules) {
            boolean matched = !query.isEmpty() ? module.matches(query) : selected.accepts(module.category());
            if (matched) visibleModules.add(module);
        }
        scroll.reset();
        if (changed) contentTransition.snap(.25F).animateTo(1F);
    }

    private String normalizedQuery() {
        return search.text().trim().toLowerCase(Locale.ROOT);
    }

    private boolean showsOverview() {
        return normalizedQuery().isEmpty() && selected == ClickGuiCategory.OVERVIEW;
    }

    private String pageTitle() {
        return normalizedQuery().isEmpty() ? selected.title() : "Search";
    }

    private String contentHeading() {
        if (!normalizedQuery().isEmpty()) {
            return visibleModules.size() + (visibleModules.size() == 1 ? " result for \"" : " results for \"")
                + search.text().trim() + '"';
        }
        if (selected == ClickGuiCategory.OVERVIEW) return "Status";
        return visibleModules.size() + (visibleModules.size() == 1 ? " module" : " modules");
    }

    private String actionLabel() {
        return anyExpanded() ? "Collapse all" : "Expand all";
    }

    private float actionWidth() {
        return fonts.regular(9F).width(actionLabel()) + 26F;
    }

    private float actionX() {
        return PANEL_X + PANEL_WIDTH - CARD_INSET - actionWidth();
    }

    private boolean anyExpanded() {
        for (ModuleComponent module : visibleModules) if (module.expanded()) return true;
        return false;
    }

    private void toggleAllExpansion() {
        boolean collapse = anyExpanded();
        for (ModuleComponent module : visibleModules) {
            module.setExpanded(!collapse, true);
            core.config().get().clickGui.expandedModules.remove(module.id());
            if (!collapse && module.expanded()) core.config().get().clickGui.expandedModules.add(module.id());
        }
        core.config().saveSoon();
    }

    private boolean canGoBack() {
        return !normalizedQuery().isEmpty() || selected != section.defaultCategory();
    }

    private void goBack() {
        if (!normalizedQuery().isEmpty()) {
            search.clear();
            refreshVisible();
            return;
        }
        select(section.defaultCategory());
    }

    private float contentCardX() {
        return section.categories().length == 0
            ? PANEL_X + CARD_INSET
            : PANEL_X + CARD_INSET + CategoryCard.WIDTH + CARD_GAP;
    }

    private float contentCardWidth() {
        return PANEL_X + PANEL_WIDTH - CARD_INSET - contentCardX();
    }

    private float listX() { return contentCardX() + LIST_INSET; }
    private float listY() { return BODY_Y + LIST_TOP; }
    private float listWidth() { return contentCardWidth() - LIST_INSET * 2F; }
    private float listHeight() { return BODY_HEIGHT - LIST_TOP - LIST_INSET; }

    private void selectSection(ClickGuiSection next) {
        if (section == next) return;
        search.clear();
        section = next;
        categoryCard.resetIndicator();
        select(next == ClickGuiSection.MODULES ? lastModuleCategory : next.defaultCategory());
    }

    private void select(ClickGuiCategory category) {
        if (selected == category) {
            refreshVisible();
            return;
        }
        selected = category;
        if (section == ClickGuiSection.MODULES) lastModuleCategory = category;
        core.config().get().clickGui.selectedCategory = category.title();
        core.config().saveSoon();
        refreshVisible();
    }

    private void beginClose() {
        if (closing) return;
        closing = true;
        for (ModuleComponent module : modules) module.cancelCapture();
        visibility.animateTo(0F);
    }

    private void updateFitScale() {
        float availableWidth = Math.max(1F, width - 16F);
        float availableHeight = Math.max(1F, height - 16F);
        fitScale = Math.min(1F, Math.min(availableWidth / WINDOW_WIDTH, availableHeight / WINDOW_HEIGHT));
    }

    /** The window is fixed in place, so it always sits centred for the current screen size. */
    private void centerWindow() {
        windowX = (width - WINDOW_WIDTH * fitScale) / 2F;
        windowY = (height - WINDOW_HEIGHT * fitScale) / 2F;
    }

    private float localX(float screenX) { return (screenX - visualX) / visualScale; }
    private float localY(float screenY) { return (screenY - visualY) / visualScale; }

    private static boolean inside(float mouseX, float mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }
}
