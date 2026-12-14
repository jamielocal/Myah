package dev.myah.ui.screen;

import dev.myah.MyahMod;
import dev.myah.account.AccountLibrary;
import dev.myah.account.AccountLoginService;
import dev.myah.account.AccountSession;
import dev.myah.account.SkinService;
import dev.myah.account.MinecraftProfileService;
import dev.myah.api.stats.PlayerStatsResult;
import dev.myah.config.AccountRecord;
import dev.myah.core.MyahCore;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.BrandLogo;
import dev.myah.ui.UiTheme;
import dev.myah.ui.clickgui.animation.Animation;
import dev.myah.ui.clickgui.animation.Easing;
import dev.myah.ui.clickgui.component.SearchBox;
import dev.myah.ui.clickgui.layout.ScrollController;
import dev.myah.ui.clickgui.render.ClickGuiRenderer;
import dev.myah.ui.component.Button;
import dev.myah.ui.component.TextField;
import java.util.Locale;
import java.awt.FileDialog;
import java.awt.Frame;
import java.awt.Desktop;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import net.minecraft.client.resources.SkinManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

/**
 * Account manager, restyled to share the Rocket ClickGUI's window chrome: a rounded shadowed card with a
 * left navigation sidebar, an animated search box, an entrance/exit reveal, and inertial list scrolling.
 * All account, login, skin, tag, and stats logic is unchanged from the previous layout.
 */
public final class AccountsScreen extends MyahScreen {
    private static final ResourceLocation BACK_ARROW = new ResourceLocation("myah", "textures/gui/arrow_back.png");
    private static final String REFRESH_TOKEN_KEY = "account-refresh-token";
    private static final String TYPE_REFRESH = "Refresh Token";
    private static final String TYPE_MS = "MS Login";
    private static final String TYPE_CRACKED = "Cracked";
    private static final String TYPE_COOKIE = "Cookie File";
    private static final String TYPE_SESSION = "Session Token";
    private static final float PANEL_WIDTH = 700F;
    private static final float PANEL_HEIGHT = 460F;
    private static final float SIDEBAR_WIDTH = 142F;
    private static final float HEADER_HEIGHT = 52F;
    private static final float FOOTER_HEIGHT = 25F;
    private static final float PAD = 14F;
    private static final float NAV_TOP = HEADER_HEIGHT + 12F;
    private static final float NAV_ROW = 28F;
    private static final float CONTENT_TOP = 98F;
    private static final float CONTENT_BOTTOM = PANEL_HEIGHT - FOOTER_HEIGHT - 9F;
    private static final float ROW_HEIGHT = 68F;
    private static final float ROW_GAP = 7F;
    /** Sidebar navigation order; each opens the same method popup as before. */
    private static final Mode[] NAV_MODES = {Mode.COOKIE, Mode.REFRESH_TOKEN, Mode.MS_LOGIN, Mode.CRACKED, Mode.ALT_SHOPS};

    private final GuiScreen parent;
    private final MyahCore core = MyahCore.get();
    private final FontManager fonts = core.fonts();
    private final AccountLoginService login = new AccountLoginService(core.http(), core.executor(), core.config().get().accountCheck);
    private final SkinService skins = new SkinService(core.executor());
    private final MinecraftProfileService profiles = new MinecraftProfileService(core.http());
    private final List<AccountRow> rows = new ArrayList<AccountRow>();
    private final Animation reveal = new Animation(0F, 230L, Easing.CUBIC_OUT);
    private final Animation navIndicator = new Animation(0F, 170L, Easing.CUBIC_OUT);
    private final ScrollController scroll = new ScrollController();
    private SearchBox search;
    private String lastSearch = "";
    private int accountCount;
    private float scale = 1F;
    private float visualX, visualY, visualScale = 1F;
    private boolean closing;
    private TextField refreshToken;
    private TextField oauthResult;
    private TextField crackedUsername;
    private TextField sessionToken;
    private TextField renameField;
    private TextField skinUrl;
    private Button submit;
    private Button importTokens;
    private Button openOauth;
    private Button copyOauth;
    private Button popupConfirm;
    private Mode mode = Mode.NONE;
    private AccountRecord editing;
    private AccountRecord acting;
    private volatile String status = "";
    private volatile boolean busy;
    private boolean oauthReady;
    private boolean refreshTokenCleared;
    private String skinVariant = SkinService.VARIANT_CLASSIC;
    private float panelX, panelY;
    private float listX, listY, listWidth, listHeight;
    private Popup popup = Popup.NONE;
    private String popupTitle = "";
    private String popupDescription = "";
    private final List<PopupOption> popupOptions = new ArrayList<PopupOption>();
    private Button popupClose;
    private final Map<String, ResourceLocation> accountSkins = new HashMap<String, ResourceLocation>();
    /** Sort and filter persist for the session so reopening the manager keeps the same view. */
    private static String sortMode = AccountLibrary.SORT_RECENT;
    private static String filterMode = AccountLibrary.FILTER_ALL;
    private Button sortButton;
    private Button filterButton;
    private TextField tagsField;
    private AccountRecord overview;
    private Button overviewLogin;
    private Button overviewTags;
    private Button overviewClose;
    private final Map<String, PlayerStatsResult> accountStats = new HashMap<String, PlayerStatsResult>();
    private final Set<String> statsRequested = new HashSet<String>();
    private final Set<String> accountLookups = new HashSet<String>();

    public AccountsScreen(GuiScreen parent) { this.parent = parent; }

    @Override public void initGui() {
        super.initGui();
        UiTheme.activate(core.config().get().clickGui.theme);
        updateScale();
        placePanel();
        reveal.snap(0F).animateTo(1F);
        search = new SearchBox(fonts);
        Keyboard.enableRepeatEvents(true);
        refreshToken = new TextField(fonts, "Microsoft OAuth refresh token", true);
        refreshToken.setValue(core.credentials().get(REFRESH_TOKEN_KEY).value);
        oauthResult = new TextField(fonts, "Paste OAuth redirect URL or code", true);
        crackedUsername = new TextField(fonts, "Offline username", false);
        sessionToken = new TextField(fonts, "Minecraft session access token", true);
        renameField = new TextField(fonts, "New Minecraft username", false);
        skinUrl = new TextField(fonts, "https://example.com/skin.png", false);
        submit = new Button(fonts, "Login", this::submit).primary();
        importTokens = new Button(fonts, "Import tokens", this::importRefreshTokens).ghost();
        openOauth = new Button(fonts, "Open OAuth", () -> prepareOauth(true));
        copyOauth = new Button(fonts, "Copy Link", () -> prepareOauth(false));
        popupConfirm = new Button(fonts, "Confirm", this::confirmPopup).primary();
        popupClose = new Button(fonts, "Cancel", this::closePopup).ghost();
        tagsField = new TextField(fonts, "e.g. main, bedwars, banned", false);
        overviewLogin = new Button(fonts, "Login", () -> { AccountRecord account = overview; closePopup(); if (account != null) loginAccount(account); }).primary();
        overviewTags = new Button(fonts, "Edit tags", () -> { if (overview != null) openTags(overview); });
        overviewClose = new Button(fonts, "Close", this::closePopup).ghost();
        rebuildViewButtons();
        refreshRows();
        if (!core.config().get().accountCheck.proxyConfigured) openProxySetup();
    }

    @Override public void updateScreen() {
        search.update();
        super.updateScreen();
    }

    @Override public void onGuiClosed() {
        if (refreshTokenCleared && refreshToken.getValue().isEmpty()) core.credentials().setSecret(REFRESH_TOKEN_KEY, "");
        Keyboard.enableRepeatEvents(false);
        super.onGuiClosed();
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        // Plain title-screen panorama behind the account manager; no tint or blur.
        PanoramaBackground.draw();
        GlStateManager.disableDepth();
        if (!search.text().equals(lastSearch)) refreshRows();
        updateScale();
        placePanel();
        float opening = reveal.value();
        visualScale = scale * (.96F + .04F * opening);
        visualX = panelX + (PANEL_WIDTH * scale - PANEL_WIDTH * visualScale) / 2F;
        visualY = panelY + (PANEL_HEIGHT * scale - PANEL_HEIGHT * visualScale) / 2F;
        float mx = localX(mouseX);
        float my = localY(mouseY);

        GL11.glPushMatrix();
        try {
            ClickGuiRenderer.begin(visualX, visualY, visualScale, opening);
            try {
                GL11.glTranslatef(visualX, visualY, 0F);
                GL11.glScalef(visualScale, visualScale, 1F);
                drawPanel(mx, my, partialTicks);
            } finally {
                ClickGuiRenderer.end();
            }
        } finally {
            GL11.glPopMatrix();
            GlStateManager.color(1F, 1F, 1F, 1F);
            RenderPrimitives.restoreHudState();
        }

        if (popup != Popup.NONE) {
            GL11.glPushMatrix();
            try {
                GlStateManager.scale(scale, scale, 1F);
                drawPopup(popupLocalX(mouseX), popupLocalY(mouseY), partialTicks);
            } finally {
                GL11.glPopMatrix();
                RenderPrimitives.restoreHudState();
            }
        }

        if (closing && reveal.finished() && reveal.value() <= .001F) close();
    }

    private void drawPanel(float mouseX, float mouseY, float partialTicks) {
        float radius = UiTheme.WINDOW_RADIUS;
        ClickGuiRenderer.shadow(0F, 0F, PANEL_WIDTH, PANEL_HEIGHT, radius);
        ClickGuiRenderer.card(0F, 0F, PANEL_WIDTH, PANEL_HEIGHT, radius, UiTheme.WINDOW, UiTheme.BORDER);
        // Sidebar keeps the window's left corners but meets the content with a straight edge.
        float edge = UiTheme.BORDER_WIDTH;
        ClickGuiRenderer.rounded(edge, edge, SIDEBAR_WIDTH, PANEL_HEIGHT - edge * 2F, radius - edge, UiTheme.SIDEBAR);
        ClickGuiRenderer.rect(SIDEBAR_WIDTH - radius, edge, radius, PANEL_HEIGHT - edge * 2F, UiTheme.SIDEBAR);
        ClickGuiRenderer.rect(SIDEBAR_WIDTH, 0F, 1F, PANEL_HEIGHT, UiTheme.DIVIDER);
        ClickGuiRenderer.rect(SIDEBAR_WIDTH + 1F, HEADER_HEIGHT, PANEL_WIDTH - SIDEBAR_WIDTH - 2F, 1F, UiTheme.DIVIDER);
        drawBackArrow(mouseX, mouseY);
        drawBrand();
        drawSearch(mouseX, mouseY, partialTicks);
        drawNav(mouseX, mouseY, partialTicks);
        drawToolbar(mouseX, mouseY, partialTicks);
        drawList(mouseX, mouseY, partialTicks);
        drawFooter();
    }

    private void drawBackArrow(float mouseX, float mouseY) {
        boolean hovered = inside(mouseX, mouseY, 8F, (HEADER_HEIGHT - 20F) / 2F, 20F, 20F);
        int tint = hovered ? UiTheme.TEXT : UiTheme.MUTED;
        int size = 13;
        GlStateManager.pushMatrix();
        try {
            mc.getTextureManager().bindTexture(BACK_ARROW);
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            GlStateManager.color((tint >> 16 & 255) / 255F, (tint >> 8 & 255) / 255F, (tint & 255) / 255F,
                ClickGuiRenderer.currentOpacity());
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            drawModalRectWithCustomSizedTexture(Math.round(8F + 10F - size / 2F), Math.round((HEADER_HEIGHT - size) / 2F),
                0F, 0F, size, size, size, size);
        } finally {
            GlStateManager.popMatrix();
            GlStateManager.color(1F, 1F, 1F, 1F);
        }
    }

    private void drawBrand() {
        float size = 26F;
        float logoX = 34F;
        float logoY = (HEADER_HEIGHT - size) / 2F;
        ClickGuiRenderer.rounded(logoX - 1F, logoY - 1F, size + 2F, size + 2F, size / 2F + 1F, UiTheme.BORDER);
        RenderPrimitives.roundedImage(BrandLogo.current(), logoX, logoY, size, size, size / 2F, ClickGuiRenderer.currentOpacity());
        QuicksandFontRenderer name = fonts.medium(12F);
        QuicksandFontRenderer meta = fonts.regular(7F);
        float textX = logoX + size + 8F;
        ClickGuiRenderer.text(name, "myah", textX, logoY, UiTheme.TEXT);
        String build = MyahMod.VERSION.replace(" (beta)", "");
        ClickGuiRenderer.text(meta, build, textX, logoY + size - meta.height(), UiTheme.DIM);
    }

    private void drawSearch(float mouseX, float mouseY, float partialTicks) {
        search.bounds(SIDEBAR_WIDTH + PAD, 13F, PANEL_WIDTH - SIDEBAR_WIDTH - PAD * 2F, 26F);
        search.render(mouseX, mouseY);
    }

    private void drawNav(float mouseX, float mouseY, float partialTicks) {
        float rowX = 10F;
        float rowWidth = SIDEBAR_WIDTH - 20F;
        if (mode != Mode.NONE) {
            navIndicator.animateTo(navY(mode));
            ClickGuiRenderer.rounded(rowX, navIndicator.value(), rowWidth, NAV_ROW, 6F, UiTheme.SELECTED);
        }
        for (Mode navMode : NAV_MODES) {
            float y = navY(navMode);
            boolean active = navMode == mode;
            boolean hovered = inside(mouseX, mouseY, rowX, y, rowWidth, NAV_ROW);
            if (hovered && !active) ClickGuiRenderer.rounded(rowX, y, rowWidth, NAV_ROW, 6F, UiTheme.HOVER);
            QuicksandFontRenderer navFont = active ? fonts.medium(9.5F) : fonts.regular(9.5F);
            String label = navLabel(navMode);
            ClickGuiRenderer.text(navFont, label, rowX + 10F, y + NAV_ROW / 2F - navFont.opticalCenterY("Ag"),
                active || hovered ? UiTheme.TEXT : UiTheme.MUTED);
            if (active) ClickGuiRenderer.rounded(rowX + rowWidth - 12F, y + NAV_ROW / 2F - 2F, 4F, 4F, 2F, UiTheme.ACCENT);
        }
        float formY = navY(NAV_MODES[NAV_MODES.length - 1]) + NAV_ROW + 16F;
        float formWidth = SIDEBAR_WIDTH - 20F;
        if (mode == Mode.NONE) {
            drawCurrentSession(10F, formY);
        } else {
            drawActiveForm(10F, formY, formWidth, mouseX, mouseY, partialTicks);
        }
    }

    private void drawCurrentSession(float cardX, float sessionY) {
        float width = SIDEBAR_WIDTH - 20F;
        ClickGuiRenderer.card(cardX, sessionY, width, 56F, 5F, UiTheme.ELEVATED, UiTheme.BORDER);
        ClickGuiRenderer.text(fonts.regular(8F), "CURRENT SESSION", cardX + 10F, sessionY + 11F, UiTheme.DIM);
        ClickGuiRenderer.text(fonts.medium(10F), fit(mc.getSession().getUsername(), width - 20F),
            cardX + 10F, sessionY + 28F, UiTheme.TEXT);
    }

    private void drawActiveForm(float cardX, float formY, float formWidth, float mouseX, float mouseY, float partialTicks) {
        if (mode == Mode.COOKIE || mode == Mode.ALT_SHOPS) return;
        String title = mode == Mode.REFRESH_TOKEN ? TYPE_REFRESH : mode == Mode.MS_LOGIN ? TYPE_MS
            : mode == Mode.SESSION_TOKEN ? TYPE_SESSION : "Cracked Account";
        ClickGuiRenderer.rect(cardX, formY - 8F, formWidth, 1F, UiTheme.DIVIDER);
        ClickGuiRenderer.text(fonts.medium(9F), title, cardX, formY, UiTheme.MUTED);
        float controlY = formY + 16F;
        if (mode == Mode.MS_LOGIN && !oauthReady) {
            openOauth.bounds(cardX, controlY, formWidth, 24F).render((int) mouseX, (int) mouseY, partialTicks);
            copyOauth.bounds(cardX, controlY + 28F, formWidth, 24F).render((int) mouseX, (int) mouseY, partialTicks);
            return;
        }
        TextField field = activeField();
        if (field == null) return;
        field.bounds(cardX, controlY, formWidth, 24F).render((int) mouseX, (int) mouseY, partialTicks);
        submit.bounds(cardX, controlY + 28F, formWidth, 24F).render((int) mouseX, (int) mouseY, partialTicks);
    }

    private void drawToolbar(float mouseX, float mouseY, float partialTicks) {
        float contentX = SIDEBAR_WIDTH + PAD;
        String heading = lastSearch.isEmpty() && AccountLibrary.FILTER_ALL.equals(filterMode)
            ? accountCount + (accountCount == 1 ? " saved account" : " saved accounts")
            : rows.size() + " of " + accountCount + " accounts";
        ClickGuiRenderer.text(fonts.medium(14F), "Account Library", contentX, 58F, UiTheme.TEXT);
        ClickGuiRenderer.text(fonts.regular(8.5F), heading, contentX, 78F, UiTheme.DIM);

        float buttonY = 58F, buttonHeight = 22F;
        float importWidth = fonts.regular(9F).width("Import tokens") + 24F;
        float filterWidth = fonts.regular(9F).width(filterButton == null ? "" : "Filter: " + filterLabel(filterMode)) + 24F;
        float sortWidth = fonts.regular(9F).width("Sort: " + sortMode) + 24F;
        float importX = PANEL_WIDTH - PAD - importWidth;
        float filterX = importX - 8F - filterWidth;
        float sortX = filterX - 8F - sortWidth;
        sortButton.bounds(sortX, buttonY, sortWidth, buttonHeight).render((int) mouseX, (int) mouseY, partialTicks);
        filterButton.bounds(filterX, buttonY, filterWidth, buttonHeight).render((int) mouseX, (int) mouseY, partialTicks);
        importTokens.bounds(importX, buttonY, importWidth, buttonHeight).render((int) mouseX, (int) mouseY, partialTicks);
    }

    private void drawList(float mouseX, float mouseY, float partialTicks) {
        float contentX = SIDEBAR_WIDTH + PAD;
        float contentWidth = PANEL_WIDTH - contentX - PAD;
        listX = contentX;
        listY = CONTENT_TOP;
        listWidth = contentWidth;
        listHeight = CONTENT_BOTTOM - CONTENT_TOP;
        float contentHeight = rows.isEmpty() ? 0F : rows.size() * (ROW_HEIGHT + ROW_GAP) - ROW_GAP;
        float offset = scroll.update(contentHeight, listHeight);
        ClickGuiRenderer.pushScissor(listX, listY, listWidth, listHeight);
        try {
            for (int index = 0; index < rows.size(); index++) {
                float y = listY + index * (ROW_HEIGHT + ROW_GAP) - offset;
                if (y + ROW_HEIGHT < listY || y > listY + listHeight) continue;
                rows.get(index).bounds(listX, y, listWidth, ROW_HEIGHT).render((int) mouseX, (int) mouseY, partialTicks);
            }
        } finally {
            ClickGuiRenderer.popScissor();
        }
        if (rows.isEmpty()) {
            String message = accountCount == 0 ? "Your account library is empty" : "No matching accounts";
            QuicksandFontRenderer messageFont = fonts.regular(10F);
            ClickGuiRenderer.text(messageFont, message, listX + (listWidth - messageFont.width(message)) / 2F, listY + 28F, UiTheme.TEXT);
            String hint = accountCount == 0 ? "Choose a login method on the left to add one." : "Try another search, or set Filter to All.";
            QuicksandFontRenderer hintFont = fonts.regular(9F);
            ClickGuiRenderer.text(hintFont, hint, listX + (listWidth - hintFont.width(hint)) / 2F, listY + 48F, UiTheme.DIM);
        }
        if (scroll.maximum() > .5F) {
            float trackX = PANEL_WIDTH - 7F;
            float thumbHeight = Math.max(22F, listHeight * listHeight / (contentHeight + listHeight));
            float thumbY = listY + (listHeight - thumbHeight) * scroll.offset() / scroll.maximum();
            ClickGuiRenderer.rounded(trackX - .5F, listY, 3F, listHeight, 1.5F, UiTheme.ELEVATED);
            ClickGuiRenderer.rounded(trackX - .5F, thumbY, 3F, thumbHeight, 1.5F, UiTheme.DISABLED);
        }
    }

    private void drawFooter() {
        QuicksandFontRenderer font = fonts.regular(8F);
        float textY = PANEL_HEIGHT - FOOTER_HEIGHT / 2F - font.opticalCenterY("Ag");
        ClickGuiRenderer.rect(PAD, PANEL_HEIGHT - FOOTER_HEIGHT, PANEL_WIDTH - PAD * 2F, 1F, UiTheme.DIVIDER);
        String username = core.users().isSignedIn() ? core.config().get().users.username : "Guest";
        String identity = "Signed in as " + username + " (" + core.users().role() + ')';
        long latency = core.users().serviceLatencyMs();
        String ping = latency < 0L ? "myah: -- ms" : "myah: " + latency + " ms";
        String footer = status.isEmpty() ? identity : (busy ? "Working...  " : "") + status;
        ClickGuiRenderer.text(font, fit(footer, PANEL_WIDTH - PAD * 2F - 150F), PAD, textY, status.isEmpty() ? UiTheme.DIM : UiTheme.MUTED);
        ClickGuiRenderer.text(font, ping, PANEL_WIDTH - PAD - font.width(ping), textY, UiTheme.DIM);
    }

    private void drawPopup(int mouseX, int mouseY, float partialTicks) {
        if (popup == Popup.NONE) return;
        if (popup == Popup.OVERVIEW) { drawOverview(mouseX, mouseY, partialTicks); return; }
        boolean hasField = popupField() != null;
        float popupWidth = 340F;
        float popupHeight = 104F + popupOptions.size() * 32F + (hasField ? 62F : 0F);
        float x = (width / scale - popupWidth) / 2F;
        float y = (height / scale - popupHeight) / 2F;
        RenderPrimitives.roundedRect(0F, 0F, width / scale, height / scale, 0F, 0x88000000);
        UiTheme.window(x, y, popupWidth, popupHeight);
        fonts.medium(14F).draw(popupTitle, x + 20F, y + 18F, UiTheme.TEXT);
        fonts.regular(9F).draw(fit(popupDescription, popupWidth - 40F), x + 20F, y + 42F, UiTheme.MUTED);
        float cursorY = y + 62F;
        if (hasField) {
            popupField().bounds(x + 20F, cursorY, popupWidth - 40F, 26F).render(mouseX, mouseY, partialTicks);
            popupConfirm.bounds(x + 20F, cursorY + 30F, popupWidth - 40F, 26F).render(mouseX, mouseY, partialTicks);
            cursorY += 62F;
        }
        for (PopupOption option : popupOptions) {
            option.button.bounds(x + 20F, cursorY, popupWidth - 40F, 26F).render(mouseX, mouseY, partialTicks);
            cursorY += 32F;
        }
        popupClose.bounds(x + 20F, y + popupHeight - 34F, popupWidth - 40F, 26F).render(mouseX, mouseY, partialTicks);
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button) throws java.io.IOException {
        super.mouseClicked(mouseX, mouseY, button);
        if (closing) return;
        if (popup != Popup.NONE) {
            int x = popupLocalX(mouseX), y = popupLocalY(mouseY);
            if (popup == Popup.OVERVIEW) {
                if (!busy && overviewLogin.mouseClicked(x, y, button)) return;
                if (overviewTags.mouseClicked(x, y, button)) return;
                overviewClose.mouseClicked(x, y, button);
                return;
            }
            TextField field = popupField();
            if (field != null) {
                if (field.mouseClicked(x, y, button)) return;
                if (popupConfirm.mouseClicked(x, y, button)) return;
            }
            for (PopupOption option : popupOptions) if (option.button.mouseClicked(x, y, button)) return;
            popupClose.mouseClicked(x, y, button);
            return;
        }
        float x = localX(mouseX);
        float y = localY(mouseY);
        if (button == 0 && inside(x, y, 8F, (HEADER_HEIGHT - 20F) / 2F, 20F, 20F)) { requestClose(); return; }
        if (search.mouseClicked(x, y, button)) return;
        if (sortButton.mouseClicked((int) x, (int) y, button)) return;
        if (filterButton.mouseClicked((int) x, (int) y, button)) return;
        if (busy) return;
        if (importTokens.mouseClicked((int) x, (int) y, button)) return;
        if (button == 0) {
            float rowX = 10F, rowWidth = SIDEBAR_WIDTH - 20F;
            for (Mode navMode : NAV_MODES) {
                if (inside(x, y, rowX, navY(navMode), rowWidth, NAV_ROW)) { openPopup(navMode); return; }
            }
        }
        for (AccountRow row : rows) if (row.mouseClicked((int) x, (int) y, button)) return;
        if (mode == Mode.MS_LOGIN && !oauthReady) {
            if (openOauth.mouseClicked((int) x, (int) y, button) || copyOauth.mouseClicked((int) x, (int) y, button)) return;
        }
        TextField field = activeField();
        if (field != null && field.mouseClicked((int) x, (int) y, button)) return;
        submit.mouseClicked((int) x, (int) y, button);
    }

    @Override protected void keyTyped(char character, int keyCode) throws java.io.IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (popup != Popup.NONE) closePopup();
            else requestClose();
            return;
        }
        if (closing) return;
        if (popup != Popup.NONE) {
            TextField field = popupField();
            if (field != null) {
                if (field.keyTyped(character, keyCode)) return;
                if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) confirmPopup();
            }
            return;
        }
        if (keyCode == Keyboard.KEY_F && (Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL))) {
            search.focus();
            return;
        }
        if (search.keyTyped(character, keyCode)) { refreshRows(); return; }
        if (busy) return;
        if (mode == Mode.REFRESH_TOKEN && keyCode == Keyboard.KEY_A
            && (Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL))) {
            refreshToken.setValue("");
            refreshTokenCleared = true;
            return;
        }
        TextField field = activeField();
        if (field != null && field.keyTyped(character, keyCode)) return;
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) { submit(); return; }
        super.keyTyped(character, keyCode);
    }

    @Override public void handleMouseInput() throws java.io.IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0 || closing || popup != Popup.NONE) return;
        float pointerX = Mouse.getEventX() * (float) width / mc.displayWidth;
        float pointerY = height - Mouse.getEventY() * (float) height / mc.displayHeight - 1F;
        float x = localX(pointerX);
        float y = localY(pointerY);
        if (inside(x, y, listX, listY, listWidth, listHeight)) scroll.wheel(wheel);
    }

    @Override public boolean doesGuiPauseGame() { return false; }

    private void requestClose() {
        if (closing) return;
        closing = true;
        reveal.animateTo(0F);
    }

    // --- rename -------------------------------------------------------------

    /** Changes the actual Java profile name, rather than a local account label. */
    private void openRename(AccountRecord account) {
        if (busy) return;
        if (TYPE_CRACKED.equals(account.type)) {
            status = "Offline accounts cannot change a Minecraft profile name";
            return;
        }
        acting = account;
        popup = Popup.RENAME;
        popupTitle = "Change Minecraft name";
        popupDescription = "Changes your real Java name. 30-day cooldown applies.";
        renameField.setValue(account.username);
        popupOptions.clear();
    }

    private void applyRename() {
        if (busy || acting == null) {
            return;
        }
        final AccountRecord account = acting;
        final String value = renameField.getValue().trim();
        if (!MinecraftProfileService.validName(value)) {
            status = "Minecraft name must be 3-16 letters, numbers, or underscores";
            return;
        }
        if (value.equals(account.username)) {
            status = "Enter a different Minecraft name";
            return;
        }
        acting = null;
        closePopup();
        withAccessToken(account, token -> profiles.rename(token, value).whenComplete((name, failure) ->
            Minecraft.getMinecraft().addScheduledTask(() -> {
                busy = false;
                if (failure != null) {
                    fail(failure);
                    return;
                }
                account.username = name;
                core.accounts().upsert(account);
                AccountSession.renameProfile(account.uuid, name);
                status = "Minecraft name changed to " + name + (mc.theWorld != null ? "; rejoin to refresh in-game" : "");
                refreshRows();
            })));
    }

    // --- skins --------------------------------------------------------------

    private void openSkin(AccountRecord account) {
        if (busy) return;
        if (TYPE_CRACKED.equals(account.type)) { status = "Cracked accounts cannot change skins"; return; }
        acting = account;
        popup = Popup.SKIN;
        popupTitle = "Change skin";
        popupDescription = "Applies to " + account.username + " through your Minecraft profile.";
        popupOptions.clear();
        addPopupOption("Model: " + (SkinService.VARIANT_SLIM.equals(skinVariant) ? "Slim" : "Classic"), this::toggleVariant);
        addPopupOption("Choose PNG file", this::chooseSkinFile);
        addPopupOption("Apply from URL", this::openSkinUrl);
        addPopupOption("Reset to default", this::resetSkin);
    }

    private void toggleVariant() {
        skinVariant = SkinService.VARIANT_SLIM.equals(skinVariant)
            ? SkinService.VARIANT_CLASSIC : SkinService.VARIANT_SLIM;
        if (acting != null) openSkin(acting);
    }

    private void openSkinUrl() {
        popup = Popup.SKIN_URL;
        popupTitle = "Skin from URL";
        popupDescription = "Mojang downloads the PNG from this https address.";
        skinUrl.setValue("");
        popupOptions.clear();
    }

    private void chooseSkinFile() {
        final AccountRecord account = acting;
        File chosen;
        try {
            FileDialog dialog = new FileDialog((Frame) null, "Choose skin PNG", FileDialog.LOAD);
            dialog.setVisible(true);
            if (dialog.getFile() == null || dialog.getDirectory() == null) return;
            chosen = new File(dialog.getDirectory(), dialog.getFile());
        } catch (Throwable failure) {
            status = "File picker unavailable";
            return;
        }
        final File file = chosen;
        closePopup();
        withAccessToken(account, token -> runSkinTask(skins.applyFile(token, file, skinVariant), account));
    }

    private void applySkinUrl() {
        final AccountRecord account = acting;
        final String value = skinUrl.getValue().trim();
        if (value.isEmpty()) { status = "Enter a skin URL"; return; }
        closePopup();
        withAccessToken(account, token -> runSkinTask(skins.applyUrl(token, value, skinVariant), account));
    }

    private void resetSkin() {
        final AccountRecord account = acting;
        closePopup();
        withAccessToken(account, token -> runSkinTask(skins.reset(token), account));
    }

    private void runSkinTask(CompletableFuture<String> task, final AccountRecord account) {
        task.whenComplete((message, failure) -> Minecraft.getMinecraft().addScheduledTask(() -> {
            busy = false;
            if (failure != null) { fail(failure); return; }
            status = message + " for " + account.username;
            refreshAccountSkin(account);
        }));
    }

    /** Fetches fresh signed texture properties off-thread to bypass stale profile previews. */
    private void refreshAccountSkin(final AccountRecord account) {
        accountLookups.add(account.id);
        core.executor().supply(() -> mc.getSessionService().fillProfileProperties(
            new GameProfile(MinecraftProfileService.profileUuid(account.uuid), account.username), true))
            .whenComplete((profile, failure) -> Minecraft.getMinecraft().addScheduledTask(() -> {
                if (failure != null || profile == null || !profile.getProperties().containsKey("textures")) {
                    accountLookups.remove(account.id);
                    status = "Skin changed; preview is still updating";
                    return;
                }
                mc.getSkinManager().loadProfileTextures(profile, new SkinManager.SkinAvailableCallback() {
                    @Override public void skinAvailable(MinecraftProfileTexture.Type type, ResourceLocation location, MinecraftProfileTexture texture) {
                        if (type == MinecraftProfileTexture.Type.SKIN) {
                            accountSkins.put(account.id, location);
                        }
                    }
                }, true);
            }));
    }

    /**
     * Reuses the live token for the selected profile or re-authenticates its saved credentials.
     * Ownership is verified before any mutation, and rotated refresh credentials are retained.
     */
    private void withAccessToken(final AccountRecord account, final Consumer<String> action) {
        if (account == null) return;
        if (busy || TYPE_CRACKED.equals(account.type)) {
            status = "This action requires an authenticated Minecraft account";
            return;
        }
        busy = true;
        status = "Contacting Mojang...";
        String sessionUuid = compact(mc.getSession().getPlayerID());
        if (!sessionUuid.isEmpty() && sessionUuid.equals(compact(account.uuid))) {
            String token = mc.getSession().getToken();
            if (token != null && !token.isEmpty() && !"0".equals(token)) {
                verifyAndAct(account, token, action);
                return;
            }
        }
        CompletableFuture<AccountLoginService.LoginResult> result =
            TYPE_SESSION.equals(account.type) ? login.loginWithSessionToken(account.secret)
            : TYPE_COOKIE.equals(account.type) ? login.loginWithCookies(account.secret)
            : login.loginWithRefreshToken(account.secret);
        result.whenComplete((value, failure) -> Minecraft.getMinecraft().addScheduledTask(() -> {
            if (failure != null) { fail(failure); return; }
            verifyAndAct(account, value.accessToken, token -> {
                if (value.accountSecret != null && !value.accountSecret.isEmpty()) {
                    account.secret = value.accountSecret;
                    core.accounts().upsert(account);
                }
                action.accept(token);
            });
        }));
    }

    private void verifyAndAct(AccountRecord account, String token, Consumer<String> action) {
        profiles.verifyProfile(token, account.uuid).whenComplete((ignored, failure) ->
            Minecraft.getMinecraft().addScheduledTask(() -> {
                if (failure != null) {
                    fail(failure);
                    return;
                }
                action.accept(token);
            }));
    }

    private static String compact(String uuid) {
        return uuid == null ? "" : uuid.replace("-", "").toLowerCase(java.util.Locale.ROOT);
    }

    // --- login flows --------------------------------------------------------

    private void openPopup(Mode selected) {
        if (busy) return;
        mode = selected;
        editing = null;
        oauthReady = false;
        status = "";
        popup = Popup.forMode(selected);
        popupTitle = selected == Mode.REFRESH_TOKEN ? TYPE_REFRESH
            : selected == Mode.MS_LOGIN ? TYPE_MS
            : selected == Mode.CRACKED ? "Cracked Account"
            : selected == Mode.ALT_SHOPS ? "Alt Shops" : "Cookie Login";
        popupDescription = selected == Mode.REFRESH_TOKEN ? "Choose how to add a Microsoft refresh token."
            : selected == Mode.MS_LOGIN ? "Choose how to start the Microsoft OAuth flow."
            : selected == Mode.ALT_SHOPS ? "Choose an alt shop to configure."
            : selected == Mode.CRACKED ? "Open the offline username form."
            : "Choose a cookie file or a Minecraft session token.";
        popupOptions.clear();
        if (selected == Mode.REFRESH_TOKEN) {
            addPopupOption("Enter token", () -> chooseMode(Mode.REFRESH_TOKEN));
            addPopupOption("Import file", () -> { closePopup(); importRefreshTokens(); });
            addPopupOption("Configure OAuth proxy", this::openOAuthProxySetup);
        } else if (selected == Mode.MS_LOGIN) {
            addPopupOption("Use Minecraft session", this::loginWithCurrentSession);
            addPopupOption("Open OAuth page", () -> { chooseMode(Mode.MS_LOGIN); prepareOauth(true); });
            addPopupOption("Copy OAuth link", () -> { chooseMode(Mode.MS_LOGIN); prepareOauth(false); });
            addPopupOption("Configure OAuth proxy", this::openOAuthProxySetup);
        } else if (selected == Mode.CRACKED) {
            addPopupOption("Enter username", () -> chooseMode(Mode.CRACKED));
        } else if (selected == Mode.COOKIE) {
            addPopupOption("Cookie file", this::chooseCookieFile);
            addPopupOption("Session token", () -> chooseMode(Mode.SESSION_TOKEN));
        } else if (selected == Mode.ALT_SHOPS) {
            addPopupOption("Fernan.club", () -> openShop(AltShopScreen.Shop.FERNAN));
            addPopupOption("Localts.store", () -> openShop(AltShopScreen.Shop.LOCALTS));
        }
    }

    private void openProxySetup() {
        popup = Popup.PROXY_SETUP;
        popupTitle = "Account connection";
        popupDescription = "Choose the connection used by built-in account checks.";
        popupOptions.clear();
        addPopupOption("Use direct connection", () -> finishProxySetup(""));
        addPopupOption("Use bundled SOCKS5 list", () -> finishProxySetup("", true));
        addPopupOption("Choose my proxy file", this::chooseProxyFile);
    }

    private void chooseProxyFile() {
        try {
            FileDialog dialog = new FileDialog((Frame) null, "Choose proxy file", FileDialog.LOAD);
            dialog.setVisible(true);
            if (dialog.getFile() != null && dialog.getDirectory() != null) {
                finishProxySetup(new File(dialog.getDirectory(), dialog.getFile()).getAbsolutePath());
            }
        } catch (Throwable failure) {
            status = "File picker unavailable";
        }
    }

    private void chooseCookieFile() {
        try {
            FileDialog dialog = new FileDialog((Frame) null, "Choose Microsoft cookie file", FileDialog.LOAD);
            dialog.setVisible(true);
            if (dialog.getFile() != null && dialog.getDirectory() != null) {
                closePopup();
                loginWithCookieFile(new File(dialog.getDirectory(), dialog.getFile()));
            }
        } catch (Throwable failure) {
            status = "File picker unavailable";
        }
    }

    private void openOAuthProxySetup() {
        popup = Popup.PROXY_SETUP;
        popupTitle = "OAuth connection";
        popupDescription = "Only use a trusted proxy; it carries OAuth requests.";
        popupOptions.clear();
        addPopupOption("Use direct connection", () -> finishOAuthProxySetup("", false));
        addPopupOption("Choose SOCKS5 or HTTPS proxy file", this::chooseOAuthProxyFile);
    }

    private void chooseOAuthProxyFile() {
        try {
            FileDialog dialog = new FileDialog((Frame) null, "Choose OAuth proxy file", FileDialog.LOAD);
            dialog.setVisible(true);
            if (dialog.getFile() != null && dialog.getDirectory() != null) {
                finishOAuthProxySetup(new File(dialog.getDirectory(), dialog.getFile()).getAbsolutePath(), true);
            }
        } catch (Throwable failure) {
            status = "File picker unavailable";
        }
    }

    private void finishOAuthProxySetup(String proxyFile, boolean enabled) {
        core.config().get().accountCheck.oauthProxyEnabled = enabled;
        core.config().get().accountCheck.oauthProxyFile = proxyFile;
        core.config().saveSoon();
        status = enabled ? "OAuth proxy file selected" : "OAuth logins use a direct connection";
        closePopup();
    }

    private void finishProxySetup(String proxyFile) {
        finishProxySetup(proxyFile, false);
    }

    private void finishProxySetup(String proxyFile, boolean useBundledProxies) {
        core.config().get().accountCheck.proxyConfigured = true;
        core.config().get().accountCheck.useBundledProxies = useBundledProxies;
        core.config().get().accountCheck.proxyFile = proxyFile;
        core.config().saveSoon();
        status = useBundledProxies ? "Bundled SOCKS5 list selected"
            : proxyFile.isEmpty() ? "Account checks use a direct connection" : "Proxy file selected";
        closePopup();
    }

    private void addPopupOption(String label, Runnable action) {
        popupOptions.add(new PopupOption(new Button(fonts, label, action)));
    }

    private TextField popupField() {
        if (popup == Popup.TAGS) return tagsField;
        if (popup == Popup.RENAME) return renameField;
        if (popup == Popup.SKIN_URL) return skinUrl;
        return null;
    }

    private void confirmPopup() {
        if (popup == Popup.TAGS) saveTags();
        else if (popup == Popup.RENAME) applyRename();
        else if (popup == Popup.SKIN_URL) applySkinUrl();
    }

    private void chooseMode(Mode selected) {
        closePopup();
        mode = selected;
        editing = null;
        oauthReady = false;
        status = "";
    }

    private void openShop(AltShopScreen.Shop shop) {
        closePopup();
        mc.displayGuiScreen(new AltShopScreen(this, shop));
    }

    private void closePopup() {
        popup = Popup.NONE;
        popupOptions.clear();
        overview = null;
    }

    private TextField activeField() {
        if (mode == Mode.REFRESH_TOKEN) return refreshToken;
        if (mode == Mode.MS_LOGIN && oauthReady) return oauthResult;
        if (mode == Mode.CRACKED) return crackedUsername;
        if (mode == Mode.SESSION_TOKEN) return sessionToken;
        return null;
    }

    private void submit() {
        if (busy) return;
        if (mode == Mode.REFRESH_TOKEN) loginWithRefreshToken(refreshToken.getValue(), editing == null ? TYPE_REFRESH : editing.type);
        else if (mode == Mode.MS_LOGIN && oauthReady) loginWithAuthorizationCode();
        else if (mode == Mode.CRACKED) loginCracked();
        else if (mode == Mode.SESSION_TOKEN) loginWithSessionToken(sessionToken.getValue(), editing == null ? TYPE_SESSION : editing.type);
    }

    private void prepareOauth(boolean open) {
        oauthReady = true;
        status = "OAuth link ready";
        if (open) {
            try {
                if (!Desktop.isDesktopSupported()) throw new IllegalStateException();
                Desktop.getDesktop().browse(new URI(AccountLoginService.authorizationUrl()));
                status = "OAuth page opened; paste the redirect URL here";
            } catch (Exception ignored) { status = "Use Copy Link, then paste the redirect URL here"; }
        } else {
            try {
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(AccountLoginService.authorizationUrl()), null);
                status = "OAuth link copied; open it and paste the redirect URL here";
            } catch (Exception ignored) { status = "Copy failed; use Open OAuth"; }
        }
    }

    private void loginWithAuthorizationCode() {
        busy = true; status = "Signing in...";
        login.loginWithAuthorizationCode(oauthResult.getValue()).whenComplete((result, failure) -> finishOnline(result, failure, TYPE_MS));
    }

    private void loginWithRefreshToken(String token, String type) {
        busy = true; status = "Signing in...";
        login.loginWithRefreshToken(token).whenComplete((result, failure) -> finishOnline(result, failure, type));
    }

    private void loginWithCookieFile(File file) {
        busy = true; status = "Reading cookie file...";
        login.loginWithCookieFile(file).whenComplete((result, failure) -> finishOnline(result, failure, TYPE_COOKIE));
    }

    private void loginWithSessionToken(String token, String type) {
        busy = true; status = "Signing in...";
        login.loginWithSessionToken(token).whenComplete((result, failure) -> finishOnline(result, failure, type));
    }

    private void loginWithCurrentSession() {
        String token = mc.getSession() == null ? "" : mc.getSession().getToken();
        if (token == null || token.trim().isEmpty()) { status = "Current Minecraft session token unavailable"; return; }
        closePopup();
        loginWithSessionToken(token, TYPE_SESSION);
    }

    private void finishOnline(AccountLoginService.LoginResult result, Throwable failure, String type) {
        if (failure != null) { fail(failure); return; }
        Minecraft.getMinecraft().addScheduledTask(() -> {
            AccountSession.useOnline(result);
            AccountRecord account = editing == null ? findAccount(result.uuid) : editing;
            if (account == null) account = new AccountRecord();
            account.username = result.username; account.uuid = result.uuid; account.type = type; account.secret = result.accountSecret;
            account.lastLogin = System.currentTimeMillis();
            core.accounts().upsert(account);
            if (!result.refreshToken.isEmpty()) { core.credentials().setSecret(REFRESH_TOKEN_KEY, result.refreshToken); refreshToken.setValue(result.refreshToken); }
            editing = null; oauthReady = false; status = "Logged in as " + result.username; busy = false; refreshRows();
            core.accountStatus().check(account);
        });
    }

    private void loginCracked() {
        try {
            AccountSession.useCracked(crackedUsername.getValue());
            String uuid = AccountSession.offlineUuid(mc.getSession().getUsername()).toString();
            AccountRecord account = editing == null ? findAccount(uuid) : editing;
            if (account == null) account = new AccountRecord();
            account.username = mc.getSession().getUsername(); account.uuid = uuid; account.type = TYPE_CRACKED; account.secret = account.username;
            account.lastLogin = System.currentTimeMillis();
            core.accounts().upsert(account); editing = null; status = "Logged in as " + account.username; refreshRows();
            core.accountStatus().check(account);
        } catch (IllegalArgumentException exception) { status = exception.getMessage(); }
    }

    private void loginAccount(AccountRecord account) {
        if (busy) return;
        if (TYPE_CRACKED.equals(account.type)) {
            editing = null;
            try {
                AccountSession.useCracked(account.username);
                account.lastLogin = System.currentTimeMillis();
                core.accounts().upsert(account);
                status = "Logged in as " + account.username;
                core.accountStatus().check(account);
                refreshRows();
            }
            catch (IllegalArgumentException exception) { status = exception.getMessage(); }
            return;
        }
        editing = account;
        if (TYPE_COOKIE.equals(account.type)) loginWithStoredCookies(account.secret);
        else if (TYPE_SESSION.equals(account.type)) loginWithSessionToken(account.secret, TYPE_SESSION);
        else loginWithRefreshToken(account.secret, account.type);
    }

    private void loginWithStoredCookies(String cookies) {
        busy = true; status = "Signing in with cookies...";
        login.loginWithCookies(cookies).whenComplete((result, failure) -> finishOnline(result, failure, TYPE_COOKIE));
    }

    private void deleteAccount(AccountRecord account) {
        core.accounts().delete(account.id); if (editing == account) editing = null; refreshRows(); scroll.reset();
    }

    private void importRefreshTokens() {
        FileDialog dialog;
        try {
            dialog = new FileDialog((Frame) null, "Import refresh tokens", FileDialog.LOAD);
            dialog.setVisible(true);
        } catch (Throwable failure) {
            status = "File picker unavailable";
            return;
        }
        if (dialog.getFile() == null || dialog.getDirectory() == null) return;
        File file = new File(dialog.getDirectory(), dialog.getFile());
        List<AccountRecord> imported = new ArrayList<AccountRecord>();
        Set<String> knownSecrets = new HashSet<String>();
        for (AccountRecord account : core.accounts().list()) knownSecrets.add(account.secret);
        int lineNumber = 0;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                String value = line.trim();
                if (value.isEmpty() || value.startsWith("#")) continue;
                int separator = value.lastIndexOf(':');
                String token = separator < 1 ? value : value.substring(0, separator).trim();
                String label = separator < 1 ? Integer.toString(lineNumber) : value.substring(separator + 1).trim();
                if (token.isEmpty() || knownSecrets.contains(token)) continue;
                AccountRecord account = new AccountRecord("Imported " + label, "", TYPE_REFRESH, token);
                account.secondaryStatus = label.isEmpty() ? "--" : label;
                imported.add(account);
                knownSecrets.add(token);
            }
        } catch (Exception exception) {
            status = "Import failed: " + exception.getClass().getSimpleName();
            return;
        }
        core.accounts().upsertAll(imported);
        refreshRows();
        status = imported.isEmpty() ? "No new refresh tokens found" : "Imported " + imported.size() + " refresh tokens";
    }

    private void refreshRows() {
        rows.clear();
        List<AccountRecord> accounts = new ArrayList<AccountRecord>(core.accounts().list());
        accountCount = accounts.size();
        lastSearch = search == null ? "" : search.text();
        if (!AccountLibrary.filters(accounts).contains(filterMode)) { filterMode = AccountLibrary.FILTER_ALL; rebuildViewButtons(); }
        for (AccountRecord account : AccountLibrary.arrange(accounts, sortMode, filterMode, lastSearch, this::isCurrentAccount)) {
            rows.add(new AccountRow(account));
        }
        scroll.reset();
    }

    // --- sort, filter, tags, overview -----------------------------------------

    private void rebuildViewButtons() {
        sortButton = new Button(fonts, "Sort: " + sortMode, this::cycleSort).ghost();
        filterButton = new Button(fonts, "Filter: " + filterLabel(filterMode), this::openFilter).ghost();
    }

    private void cycleSort() {
        int next = (AccountLibrary.SORTS.indexOf(sortMode) + 1) % AccountLibrary.SORTS.size();
        sortMode = AccountLibrary.SORTS.get(next);
        rebuildViewButtons();
        refreshRows();
    }

    private void openFilter() {
        if (busy) return;
        popup = Popup.FILTER;
        popupTitle = "Filter accounts";
        popupDescription = "Show one login method or one tag.";
        popupOptions.clear();
        List<String> filters = AccountLibrary.filters(core.accounts().list());
        for (int index = 0; index < filters.size() && index < 7; index++) {
            final String filter = filters.get(index);
            addPopupOption((filter.equals(filterMode) ? "> " : "") + filterLabel(filter), () -> {
                filterMode = filter;
                rebuildViewButtons();
                closePopup();
                refreshRows();
            });
        }
    }

    private static String filterLabel(String filter) {
        return filter.startsWith(AccountLibrary.TAG_FILTER) ? "Tag: " + filter.substring(AccountLibrary.TAG_FILTER.length()) : filter;
    }

    private void openTags(AccountRecord account) {
        acting = account;
        popup = Popup.TAGS;
        popupTitle = "Tags for " + account.username;
        popupDescription = "Comma-separated, up to " + AccountLibrary.MAX_TAGS + " tags of " + AccountLibrary.MAX_TAG_LENGTH + " characters.";
        tagsField.setValue(AccountLibrary.joinTags(account.tags));
        tagsField.focus();
        popupOptions.clear();
        overview = null;
    }

    private void saveTags() {
        AccountRecord account = acting;
        acting = null;
        if (account == null) { closePopup(); return; }
        account.tags = AccountLibrary.parseTags(tagsField.getValue());
        core.accounts().upsert(account);
        status = account.tags.isEmpty() ? "Tags cleared for " + account.username : "Tags saved for " + account.username;
        refreshRows();
        openOverview(account);
    }

    private void openOverview(AccountRecord account) {
        popup = Popup.OVERVIEW;
        popupOptions.clear();
        overview = account;
        requestStats(account);
    }

    /** One Hypixel lookup per account per screen; offline and never-logged-in accounts have nothing to look up. */
    private void requestStats(final AccountRecord account) {
        if (TYPE_CRACKED.equals(account.type) || account.uuid == null || account.uuid.isEmpty() || !statsRequested.add(account.id)) return;
        final java.util.UUID uuid;
        try { uuid = MinecraftProfileService.profileUuid(account.uuid); }
        catch (IllegalArgumentException invalid) { return; }
        core.hypixel().lookup(uuid, account.username).whenComplete((result, failure) ->
            Minecraft.getMinecraft().addScheduledTask(() -> accountStats.put(account.id,
                failure == null && result != null ? result : PlayerStatsResult.unavailable(uuid, account.username, "UNAVAILABLE"))));
    }

    private void drawOverview(int mouseX, int mouseY, float partialTicks) {
        AccountRecord account = overview;
        if (account == null) { closePopup(); return; }
        float w = 400F, h = 270F;
        float x = (width / scale - w) / 2F;
        float y = (height / scale - h) / 2F;
        RenderPrimitives.roundedRect(0F, 0F, width / scale, height / scale, 0F, 0x88000000);
        UiTheme.window(x, y, w, h);
        requestSkin(account);
        UiTheme.panel(x + 20F, y + 20F, 44F, 44F, 6F, UiTheme.ELEVATED);
        drawHead(account, (int) x + 24, (int) y + 24, 36);
        float textX = x + 76F;
        fonts.medium(15F).draw(fit(account.username == null || account.username.isEmpty() ? "Unknown" : account.username, w - 96F),
            textX, y + 20F, UiTheme.TEXT);
        String method = AccountLibrary.method(account.type);
        String detail = method.equals(typeLabel(account.type)) ? method : method + "  /  " + typeLabel(account.type);
        fonts.regular(9F).draw(detail, textX, y + 40F, UiTheme.DIM);
        if (account.tags == null || account.tags.isEmpty()) fonts.regular(8F).draw("No tags", textX, y + 54F, UiTheme.DISABLED);
        else drawTags(account.tags, textX, y + 52F, w - 96F);

        float tileW = (w - 50F) / 2F, tileY = y + 80F;
        infoTile("LAST LOGGED ON", AccountLibrary.ago(account.lastLogin, System.currentTimeMillis()), UiTheme.TEXT, null, x + 20F, tileY, tileW);
        String checked = account.statusCheckedAt > 0L ? "checked " + AccountLibrary.ago(account.statusCheckedAt, System.currentTimeMillis()).toLowerCase(Locale.ROOT) : null;
        infoTile("BAN STATUS", AccountLibrary.banStatus(account.secondaryStatus), AccountLibrary.banColor(account.secondaryStatus), checked,
            x + 30F + tileW, tileY, tileW);

        float statsY = y + 140F;
        UiTheme.panel(x + 20F, statsY, w - 40F, 82F, 6F, UiTheme.PANEL);
        fonts.medium(9F).draw("BEDWARS", x + 30F, statsY + 9F, UiTheme.TEXT);
        PlayerStatsResult stats = accountStats.get(account.id);
        String note = TYPE_CRACKED.equals(account.type) ? "Offline account - no Hypixel stats"
            : account.uuid == null || account.uuid.isEmpty() ? "Log in once to load stats"
            : stats == null ? "Loading stats..."
            : stats.isNicked() || !stats.isAvailable() ? "Stats unavailable" : null;
        if (note != null) {
            fonts.regular(9F).draw(note, x + 30F, statsY + 34F, UiTheme.DIM);
        } else {
            String[] labels = {"STARS", "FKDR", "WLR", "WINS"};
            String[] values = {Integer.toString(stats.getStars()), ratio(stats.getFkdr()), ratio(stats.getWlr()),
                String.format(Locale.ROOT, "%,d", stats.getBedWars().getWins())};
            float statW = (w - 60F - 18F) / 4F;
            for (int index = 0; index < labels.length; index++) {
                float sx = x + 30F + index * (statW + 6F);
                UiTheme.panel(sx, statsY + 26F, statW, 46F, 5F, UiTheme.ELEVATED);
                fonts.regular(7.5F).draw(labels[index], sx + 8F, statsY + 33F, UiTheme.DIM);
                fonts.medium(12F).draw(values[index], sx + 8F, statsY + 48F, UiTheme.TEXT);
            }
        }

        float buttonY = y + h - 36F;
        overviewLogin.bounds(x + 20F, buttonY, 110F, 24F).render(mouseX, mouseY, partialTicks);
        overviewTags.bounds(x + 136F, buttonY, 100F, 24F).render(mouseX, mouseY, partialTicks);
        overviewClose.bounds(x + w - 120F, buttonY, 100F, 24F).render(mouseX, mouseY, partialTicks);
    }

    private void infoTile(String label, String value, int color, String caption, float x, float y, float tileWidth) {
        UiTheme.panel(x, y, tileWidth, 50F, 6F, UiTheme.PANEL);
        fonts.regular(7.5F).draw(label, x + 10F, y + 9F, UiTheme.DIM);
        fonts.medium(11F).draw(fit(value, tileWidth - 20F), x + 10F, y + 22F, color);
        if (caption != null) fonts.regular(7.5F).draw(caption, x + 10F, y + 37F, UiTheme.DIM);
    }

    /** Small rounded chips; shows "+N" when the rest would not fit. */
    private void drawTags(List<String> tags, float x, float y, float maxWidth) {
        QuicksandFontRenderer font = fonts.regular(7.5F);
        float cursor = x;
        for (int index = 0; index < tags.size(); index++) {
            String tag = tags.get(index);
            float chip = font.width(tag) + 10F;
            String more = "+" + (tags.size() - index);
            if (cursor + chip > x + maxWidth - (index < tags.size() - 1 ? font.width(more) + 12F : 0F)) {
                UiTheme.panel(cursor, y, font.width(more) + 10F, 13F, 6.5F, UiTheme.ELEVATED);
                font.draw(more, cursor + 5F, y + 3F, UiTheme.DIM);
                return;
            }
            UiTheme.panel(cursor, y, chip, 13F, 6.5F, UiTheme.ELEVATED);
            font.draw(tag, cursor + 5F, y + 3F, UiTheme.MUTED);
            cursor += chip + 4F;
        }
    }

    private void drawHead(AccountRecord account, int headX, int headY, int size) {
        ResourceLocation texture = accountSkins.get(account.id);
        if (texture == null) return;
        GlStateManager.enableBlend();
        GlStateManager.color(1F, 1F, 1F, 1F);
        mc.getTextureManager().bindTexture(texture);
        drawScaledCustomSizeModalRect(headX, headY, 8F, 8F, 8, 8, size, size, 64F, 64F);
        drawScaledCustomSizeModalRect(headX, headY, 40F, 8F, 8, 8, size, size, 64F, 64F);
    }

    private static String ratio(double value) { return String.format(Locale.ROOT, "%.2f", value); }

    private boolean isCurrentAccount(AccountRecord account) {
        String current = compact(mc.getSession().getPlayerID());
        return !current.isEmpty() && current.equals(compact(account.uuid));
    }

    private void requestSkin(final AccountRecord account) {
        if (account.uuid == null || account.uuid.isEmpty() || !accountLookups.add(account.id)) return;
        try {
            final java.util.UUID uuid = MinecraftProfileService.profileUuid(account.uuid);
            accountSkins.put(account.id, DefaultPlayerSkin.getDefaultSkin(uuid));
            mc.getSkinManager().loadProfileTextures(new GameProfile(uuid, account.username), new SkinManager.SkinAvailableCallback() {
                @Override public void skinAvailable(MinecraftProfileTexture.Type type, ResourceLocation location, MinecraftProfileTexture texture) {
                    if (MinecraftProfileTexture.Type.SKIN == type) accountSkins.put(account.id, location);
                }
            }, true);
        } catch (IllegalArgumentException ignored) { }
    }

    private AccountRecord findAccount(String uuid) {
        if (uuid == null || uuid.isEmpty()) return null;
        for (AccountRecord account : core.accounts().list()) if (uuid.equals(account.uuid)) return account;
        return null;
    }

    private void fail(Throwable failure) {
        dev.myah.debug.MyahLog.reportFailure("Minecraft account action", failure);
        Throwable current = failure;
        while ((current instanceof CompletionException || current instanceof java.util.concurrent.ExecutionException) && current.getCause() != null) current = current.getCause();
        status = current.getMessage() == null ? "Request failed" : current.getMessage(); busy = false;
    }

    private String fit(String value, float maxWidth) {
        QuicksandFontRenderer font = fonts.regular(9);
        if (font.width(value) <= maxWidth) return value;
        int end = value.length();
        while (end > 0 && font.width(value.substring(0, end) + "...") > maxWidth) end--;
        return value.substring(0, end) + "...";
    }

    private static boolean inside(float px, float py, float x, float y, float width, float height) {
        return px >= x && px <= x + width && py >= y && py <= y + height;
    }

    private static String typeLabel(String type) { return type == null || type.isEmpty() ? "Unknown" : type; }
    private void close() { mc.displayGuiScreen(parent == null ? new GuiMainMenu() : parent); }

    private void updateScale() {
        scale = Math.min(1F, Math.min(Math.max(1F, width - 24F) / PANEL_WIDTH, Math.max(1F, height - 24F) / PANEL_HEIGHT));
    }

    private void placePanel() {
        panelX = Math.max(0F, (width - PANEL_WIDTH * scale) / 2F);
        panelY = Math.max(0F, (height - PANEL_HEIGHT * scale) / 2F);
    }

    private float localX(float screenX) { return (screenX - visualX) / visualScale; }
    private float localY(float screenY) { return (screenY - visualY) / visualScale; }
    private int popupLocalX(float screenX) { return Math.round(screenX / scale); }
    private int popupLocalY(float screenY) { return Math.round(screenY / scale); }

    private static String navLabel(Mode mode) {
        switch (mode) {
            case COOKIE: return "Cookie";
            case REFRESH_TOKEN: return "Refresh Token";
            case MS_LOGIN: return "MS Login";
            case CRACKED: return "Cracked";
            case ALT_SHOPS: return "Alt Shops";
            default: return "";
        }
    }

    private static float navY(Mode mode) {
        for (int index = 0; index < NAV_MODES.length; index++) if (NAV_MODES[index] == mode) return NAV_TOP + index * NAV_ROW;
        return NAV_TOP;
    }

    private enum Mode { COOKIE, SESSION_TOKEN, REFRESH_TOKEN, MS_LOGIN, CRACKED, ALT_SHOPS, NONE }

    private enum Popup {
        NONE, COOKIE, REFRESH_TOKEN, MS_LOGIN, CRACKED, ALT_SHOPS, PROXY_SETUP, RENAME, SKIN, SKIN_URL, OVERVIEW, TAGS, FILTER;
        private static Popup forMode(Mode mode) { return mode == Mode.COOKIE ? COOKIE : mode == Mode.REFRESH_TOKEN ? REFRESH_TOKEN : mode == Mode.MS_LOGIN ? MS_LOGIN : mode == Mode.CRACKED ? CRACKED : mode == Mode.ALT_SHOPS ? ALT_SHOPS : NONE; }
    }

    private static final class PopupOption {
        private final Button button;
        private PopupOption(Button button) { this.button = button; }
    }

    private final class AccountRow extends dev.myah.ui.component.UiComponent {
        private final AccountRecord account;
        private final Button switchAccount;
        private final Button delete;
        private final Button rename;
        private final Button skin;
        private final Animation hover = new Animation(0F, 110L, Easing.CUBIC_OUT);
        private AccountRow(AccountRecord account) {
            this.account = account;
            switchAccount = new Button(fonts, "Switch", () -> loginAccount(account)).primary();
            delete = new Button(fonts, "Delete", () -> deleteAccount(account)).danger();
            rename = new Button(fonts, "Rename", () -> openRename(account));
            skin = new Button(fonts, "Skin", () -> openSkin(account));
        }
        @Override public void render(int mouseX, int mouseY, float partialTicks) {
            if (y + height < listY || y > listY + listHeight) return;
            requestSkin(account);
            boolean active = isCurrentAccount(account);
            boolean hovered = contains(mouseX, mouseY);
            hover.animateTo(hovered ? 1F : 0F);
            int surface = active ? UiTheme.SELECTED : ClickGuiRenderer.mix(UiTheme.ELEVATED, UiTheme.HOVER, hover.value());
            int border = ClickGuiRenderer.mix(UiTheme.PANEL, UiTheme.BORDER, .8F);
            ClickGuiRenderer.card(x, y, width, height, 7F, surface, border);
            if (active) ClickGuiRenderer.rounded(x + 1F, y + 10F, 2F, height - 20F, 1F, UiTheme.ACCENT);
            renderHead();
            QuicksandFontRenderer nameFont = fonts.medium(11F);
            QuicksandFontRenderer detailFont = fonts.regular(8F);
            float textX = x + 46F;
            float textWidth = width - 116F;
            ClickGuiRenderer.text(nameFont, fit(account.username == null ? "Unknown" : account.username, textWidth), textX, y + 10F, UiTheme.TEXT);
            String method = AccountLibrary.method(account.type);
            ClickGuiRenderer.text(detailFont, method + "  /  ", textX, y + 26F, UiTheme.DIM);
            ClickGuiRenderer.text(detailFont, AccountLibrary.banStatus(account.secondaryStatus), textX + detailFont.width(method + "  /  "), y + 26F,
                AccountLibrary.banColor(account.secondaryStatus));
            if (account.tags != null && !account.tags.isEmpty()) drawTags(account.tags, textX, y + 44F, width - 46F - 226F);
            String badge = active ? "ACTIVE" : "SAVED";
            ClickGuiRenderer.rounded(x + width - 60F, y + 9F, 50F, 16F, 4F, active ? UiTheme.ELEVATED : UiTheme.PANEL);
            ClickGuiRenderer.text(detailFont, badge, x + width - 35F - detailFont.width(badge) / 2F, y + 13F,
                active ? UiTheme.ACCENT : UiTheme.DIM);
            float buttonY = y + height - 26F;
            switchAccount.bounds(x + width - 216F, buttonY, 58F, 20F).render(mouseX, mouseY, partialTicks);
            skin.bounds(x + width - 152F, buttonY, 40F, 20F).render(mouseX, mouseY, partialTicks);
            rename.bounds(x + width - 106F, buttonY, 50F, 20F).render(mouseX, mouseY, partialTicks);
            delete.bounds(x + width - 50F, buttonY, 40F, 20F).render(mouseX, mouseY, partialTicks);
        }
        private void renderHead() {
            ResourceLocation texture = accountSkins.get(account.id);
            if (texture == null) return;
            GlStateManager.enableBlend();
            GlStateManager.color(1F, 1F, 1F, 1F);
            mc.getTextureManager().bindTexture(texture);
            int headX = (int) x + 12;
            int headY = (int) y + 11;
            drawScaledCustomSizeModalRect(headX, headY, 8F, 8F, 8, 8, 24, 24, 64F, 64F);
            drawScaledCustomSizeModalRect(headX, headY, 40F, 8F, 8, 8, 24, 24, 64F, 64F);
        }
        @Override public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (busy || mouseY < listY || mouseY > listY + listHeight || y + height < listY || y > listY + listHeight) return false;
            if (switchAccount.mouseClicked(mouseX, mouseY, button)) return true;
            if (skin.mouseClicked(mouseX, mouseY, button)) return true;
            if (rename.mouseClicked(mouseX, mouseY, button)) return true;
            if (delete.mouseClicked(mouseX, mouseY, button)) return true;
            // Clicking the row (not a button) opens the overview; logging in needs Switch or the overview's Login.
            if (button == 0 && contains(mouseX, mouseY)) { openOverview(account); return true; }
            return false;
        }
    }
}
