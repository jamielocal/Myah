package dev.myah.ui.screen;

import dev.myah.MyahMod;
import dev.myah.account.AccountLoginService;
import dev.myah.account.AccountSession;
import dev.myah.account.SkinService;
import dev.myah.account.MinecraftProfileService;
import dev.myah.config.AccountRecord;
import dev.myah.core.MyahCore;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import dev.myah.ui.component.Button;
import dev.myah.ui.component.TextField;
import dev.myah.ui.component.SearchField;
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

/** Account manager sharing the ClickGUI card layout: methods on the left, saved accounts on the right. */
public final class AccountsScreen extends MyahScreen {
    private static final ResourceLocation BACK_ARROW = new ResourceLocation("myah", "textures/gui/arrow_back.png");
    private static final String REFRESH_TOKEN_KEY = "account-refresh-token";
    private static final String TYPE_REFRESH = "Refresh Token";
    private static final String TYPE_MS = "MS Login";
    private static final String TYPE_CRACKED = "Cracked";
    private static final String TYPE_COOKIE = "Cookie File";
    private static final String TYPE_SESSION = "Session Token";
    private static final float HEADER_HEIGHT = 54F;
    private static final float SUBHEADER_HEIGHT = 48F;
    private static final float STATUS_STRIP_HEIGHT = 26F;
    private static final float CARD_INSET = 20F;
    private static final float CARD_GAP = 12F;
    private static final float METHOD_CARD_WIDTH = 180F;
    private static final float LIST_TOP = 48F;
    private static final float LIST_INSET = 12F;
    private static final float ROW_HEIGHT = 68F;
    private static final float ROW_GAP = 7F;

    private final GuiScreen parent;
    private final MyahCore core = MyahCore.get();
    private final FontManager fonts = core.fonts();
    private final AccountLoginService login = new AccountLoginService(core.http(), core.executor(), core.config().get().accountCheck);
    private final SkinService skins = new SkinService(core.executor());
    private final MinecraftProfileService profiles = new MinecraftProfileService(core.http());
    private final Button[] methods = new Button[5];
    private final List<AccountRow> rows = new ArrayList<AccountRow>();
    private SearchField search;
    private String lastSearch = "";
    private int accountCount;
    private float layoutScale = 1F;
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
    private float scroll;
    private float panelX, panelY, panelWidth, panelHeight;
    private float listX, listY, listWidth, listHeight;
    private Popup popup = Popup.NONE;
    private String popupTitle = "";
    private String popupDescription = "";
    private final List<PopupOption> popupOptions = new ArrayList<PopupOption>();
    private Button popupClose;
    private final Map<String, ResourceLocation> accountSkins = new HashMap<String, ResourceLocation>();
    private final Set<String> accountLookups = new HashSet<String>();

    public AccountsScreen(GuiScreen parent) { this.parent = parent; }

    @Override public void initGui() {
        super.initGui();
        UiTheme.activate(core.config().get().clickGui.theme);
        layoutScale = Math.min(1F, Math.min(Math.max(1F, width - 24F) / 700F, Math.max(1F, height - 24F) / 460F));
        search = new SearchField(fonts, "Search accounts...");
        search.setValue(lastSearch);
        Keyboard.enableRepeatEvents(true);
        refreshToken = new TextField(fonts, "Microsoft OAuth refresh token", true);
        refreshToken.setValue(core.credentials().get(REFRESH_TOKEN_KEY).value);
        oauthResult = new TextField(fonts, "Paste OAuth redirect URL or code", true);
        crackedUsername = new TextField(fonts, "Offline username", false);
        sessionToken = new TextField(fonts, "Minecraft session access token", true);
        renameField = new TextField(fonts, "New Minecraft username", false);
        skinUrl = new TextField(fonts, "https://example.com/skin.png", false);
        methods[0] = new Button(fonts, "Cookie", () -> openPopup(Mode.COOKIE), () -> mode == Mode.COOKIE);
        methods[1] = new Button(fonts, "Refresh Token", () -> openPopup(Mode.REFRESH_TOKEN), () -> mode == Mode.REFRESH_TOKEN);
        methods[2] = new Button(fonts, "MS Login", () -> openPopup(Mode.MS_LOGIN), () -> mode == Mode.MS_LOGIN);
        methods[3] = new Button(fonts, "Cracked", () -> openPopup(Mode.CRACKED), () -> mode == Mode.CRACKED);
        methods[4] = new Button(fonts, "Alt Shops", () -> openPopup(Mode.ALT_SHOPS), () -> mode == Mode.ALT_SHOPS);
        submit = new Button(fonts, "Login", this::submit).primary();
        importTokens = new Button(fonts, "Import tokens", this::importRefreshTokens);
        openOauth = new Button(fonts, "Open OAuth", () -> prepareOauth(true));
        copyOauth = new Button(fonts, "Copy Link", () -> prepareOauth(false));
        popupConfirm = new Button(fonts, "Confirm", this::confirmPopup).primary();
        popupClose = new Button(fonts, "Cancel", this::closePopup).ghost();
        refreshRows();
        if (!core.config().get().accountCheck.proxyConfigured) openProxySetup();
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
        if (!search.getValue().equals(lastSearch)) refreshRows();
        panelWidth = 700F;
        panelHeight = 460F;
        panelX = (width / layoutScale - panelWidth) / 2F;
        panelY = (height / layoutScale - panelHeight) / 2F;
        int localMouseX = Math.round(mouseX / layoutScale);
        int localMouseY = Math.round(mouseY / layoutScale);
        GlStateManager.pushMatrix();
        GlStateManager.scale(layoutScale, layoutScale, 1F);
        try {
            UiTheme.window(panelX, panelY, panelWidth, panelHeight);
            renderHeader();
            renderSubheader(localMouseX, localMouseY, partialTicks);
            float bodyY = panelY + HEADER_HEIGHT + SUBHEADER_HEIGHT;
            // Leave a gap so the cards do not run into the status strip divider.
            float bodyHeight = panelHeight - HEADER_HEIGHT - SUBHEADER_HEIGHT - STATUS_STRIP_HEIGHT - 10F;
            renderMethodCard(bodyY, bodyHeight, localMouseX, localMouseY, partialTicks);
            renderAccountCard(bodyY, bodyHeight, localMouseX, localMouseY, partialTicks);
            renderStatusStrip();
            renderBackArrow(localMouseX, localMouseY);
            drawPopup(localMouseX, localMouseY, partialTicks);
        } finally {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GlStateManager.popMatrix();
        }
    }

    private void renderHeader() {
        QuicksandFontRenderer titleFont = fonts.medium(15F);
        QuicksandFontRenderer captionFont = fonts.regular(9F);
        float titleX = panelX + CARD_INSET;
        float titleY = panelY + 19F;
        titleFont.draw("Accounts", titleX, titleY, UiTheme.TEXT);
        float separatorX = titleX + titleFont.width("Accounts") + 9F;
        RenderPrimitives.rect(separatorX, titleY + 2F, 1F, titleFont.height() - 4F, UiTheme.DIVIDER);
        String caption = "Manage your Minecraft accounts";
        captionFont.draw(fit(caption, panelWidth - (separatorX - panelX) - CARD_INSET),
            separatorX + 9F, titleY + titleFont.height() - captionFont.height(), UiTheme.DIM);
        RenderPrimitives.rect(panelX + 1F, panelY + HEADER_HEIGHT, panelWidth - 2F, 1F, UiTheme.DIVIDER);
    }

    private void renderSubheader(int mouseX, int mouseY, float partialTicks) {
        QuicksandFontRenderer pageFont = fonts.medium(13F);
        pageFont.draw("Account library", panelX + 42F,
            panelY + HEADER_HEIGHT + (SUBHEADER_HEIGHT - pageFont.height()) / 2F, UiTheme.TEXT);
        search.bounds(panelX + panelWidth - CARD_INSET - 300F, panelY + HEADER_HEIGHT + 11F, 194F, 26F)
            .render(mouseX, mouseY, partialTicks);
        importTokens.bounds(panelX + panelWidth - CARD_INSET - 96F, panelY + HEADER_HEIGHT + 11F, 96F, 26F)
            .render(mouseX, mouseY, partialTicks);
    }

    private void renderBackArrow(int mouseX, int mouseY) {
        boolean hovered = contains(mouseX, mouseY, panelX + 12F, panelY + HEADER_HEIGHT + 12F, 26F, 24F);
        int tint = hovered ? UiTheme.TEXT : UiTheme.MUTED;
        int size = 13;
        mc.getTextureManager().bindTexture(BACK_ARROW);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color((tint >> 16 & 255) / 255F, (tint >> 8 & 255) / 255F, (tint & 255) / 255F, 1F);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        drawModalRectWithCustomSizedTexture(Math.round(panelX + 25F - size / 2F),
            Math.round(panelY + HEADER_HEIGHT + 24F - size / 2F), 0F, 0F, size, size, size, size);
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    private void renderMethodCard(float bodyY, float bodyHeight, int mouseX, int mouseY, float partialTicks) {
        float cardX = panelX + CARD_INSET;
        UiTheme.panel(cardX, bodyY, METHOD_CARD_WIDTH, bodyHeight, 6F, UiTheme.PANEL);
        fonts.medium(12F).draw("Add account", cardX + 16F, bodyY + 15F, UiTheme.TEXT);
        float buttonY = bodyY + LIST_TOP - 6F;
        for (Button method : methods) {
            method.bounds(cardX + 10F, buttonY, METHOD_CARD_WIDTH - 20F, 26F).render(mouseX, mouseY, partialTicks);
            buttonY += 31F;
        }
        renderActiveForm(cardX, buttonY + 8F, METHOD_CARD_WIDTH - 20F, mouseX, mouseY, partialTicks);
        if (mode == Mode.NONE) {
            float sessionY = bodyY + bodyHeight - 68F;
            UiTheme.panel(cardX + 10F, sessionY, METHOD_CARD_WIDTH - 20F, 56F, 5F, UiTheme.ELEVATED);
            fonts.regular(8F).draw("CURRENT SESSION", cardX + 20F, sessionY + 11F, UiTheme.DIM);
            fonts.medium(10F).draw(fit(mc.getSession().getUsername(), METHOD_CARD_WIDTH - 40F),
                cardX + 20F, sessionY + 28F, UiTheme.TEXT);
        }
    }

    private void renderActiveForm(float cardX, float formY, float formWidth, int mouseX, int mouseY, float partialTicks) {
        if (mode == Mode.NONE || mode == Mode.COOKIE || mode == Mode.ALT_SHOPS) return;
        String title = mode == Mode.REFRESH_TOKEN ? TYPE_REFRESH : mode == Mode.MS_LOGIN ? TYPE_MS
            : mode == Mode.SESSION_TOKEN ? TYPE_SESSION : "Cracked Account";
        UiTheme.divider(cardX + 10F, formY - 8F, formWidth);
        fonts.medium(9F).draw(title, cardX + 10F, formY, UiTheme.MUTED);
        float controlY = formY + 16F;
        if (mode == Mode.MS_LOGIN && !oauthReady) {
            openOauth.bounds(cardX + 10F, controlY, formWidth, 24F).render(mouseX, mouseY, partialTicks);
            copyOauth.bounds(cardX + 10F, controlY + 28F, formWidth, 24F).render(mouseX, mouseY, partialTicks);
            return;
        }
        TextField field = activeField();
        if (field == null) return;
        field.bounds(cardX + 10F, controlY, formWidth, 24F).render(mouseX, mouseY, partialTicks);
        submit.bounds(cardX + 10F, controlY + 28F, formWidth, 24F).render(mouseX, mouseY, partialTicks);
    }

    private void renderAccountCard(float bodyY, float bodyHeight, int mouseX, int mouseY, float partialTicks) {
        float cardX = panelX + CARD_INSET + METHOD_CARD_WIDTH + CARD_GAP;
        float cardWidth = panelX + panelWidth - CARD_INSET - cardX;
        UiTheme.panel(cardX, bodyY, cardWidth, bodyHeight, 6F, UiTheme.PANEL);
        RenderPrimitives.roundedRect(cardX + 16F, bodyY + 14F, 2.5F, 14F, 1.25F, UiTheme.ACCENT);
        String heading = lastSearch.isEmpty() ? accountCount + (accountCount == 1 ? " saved account" : " saved accounts")
            : rows.size() + " of " + accountCount + " accounts";
        fonts.medium(13F).draw(heading, cardX + 27F, bodyY + 14F, UiTheme.TEXT);
        RenderPrimitives.rect(cardX + 16F, bodyY + 38F, cardWidth - 32F, 1F, UiTheme.DIVIDER);

        listX = cardX + LIST_INSET;
        listY = bodyY + LIST_TOP;
        listWidth = cardWidth - LIST_INSET * 2F;
        listHeight = bodyHeight - LIST_TOP - LIST_INSET;
        scroll = Math.max(0F, Math.min(scroll, maxScroll()));
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        RenderPrimitives.scissor(listX * layoutScale, listY * layoutScale, listWidth * layoutScale, listHeight * layoutScale);
        for (int index = 0; index < rows.size(); index++) {
            rows.get(index).bounds(listX, listY + index * (ROW_HEIGHT + ROW_GAP) - scroll, listWidth, ROW_HEIGHT)
                .render(mouseX, mouseY, partialTicks);
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        if (rows.isEmpty()) {
            QuicksandFontRenderer empty = fonts.regular(10F);
            String message = accountCount == 0 ? "Your account library is empty" : "No matching accounts";
            empty.draw(message, listX + (listWidth - empty.width(message)) / 2F, listY + 72F, UiTheme.TEXT);
            String hint = accountCount == 0 ? "Choose a login method on the left to add one." : "Try another username or account type.";
            fonts.regular(9F).draw(hint, listX + (listWidth - fonts.regular(9F).width(hint)) / 2F, listY + 92F, UiTheme.DIM);
        }
        renderScrollbar(cardX, cardWidth);
    }

    private void renderScrollbar(float cardX, float cardWidth) {
        float maximum = maxScroll();
        if (maximum <= 0F) return;
        float total = rows.size() * (ROW_HEIGHT + ROW_GAP);
        float thumbHeight = Math.max(24F, listHeight * listHeight / total);
        float thumbY = listY + (listHeight - thumbHeight) * scroll / maximum;
        float trackX = cardX + cardWidth - 8F;
        RenderPrimitives.roundedRect(trackX, listY, 3F, listHeight, 1.5F, UiTheme.ELEVATED);
        RenderPrimitives.roundedRect(trackX, thumbY, 3F, thumbHeight, 1.5F, UiTheme.DISABLED);
    }

    private void renderStatusStrip() {
        QuicksandFontRenderer font = fonts.regular(8F);
        String username = core.users().isSignedIn() ? core.config().get().users.username : "Guest";
        String identity = "myah-" + MyahMod.VERSION + " (" + username + " | " + core.users().role() + ')';
        long latency = core.users().serviceLatencyMs();
        String ping = latency < 0L ? "myah: -- ms" : "myah: " + latency + " ms";
        float textY = panelY + panelHeight - STATUS_STRIP_HEIGHT / 2F - font.height() / 2F;
        RenderPrimitives.rect(panelX + CARD_INSET, panelY + panelHeight - STATUS_STRIP_HEIGHT,
            panelWidth - CARD_INSET * 2F, 1F, UiTheme.DIVIDER);
        String footer = status.isEmpty() ? identity : (busy ? "Working...  " : "") + status;
        font.draw(fit(footer, panelWidth - 150F), panelX + CARD_INSET, textY, status.isEmpty() ? UiTheme.DIM : UiTheme.MUTED);
        font.draw(ping, panelX + panelWidth - CARD_INSET - font.width(ping), textY, UiTheme.DIM);
    }

    private void drawPopup(int mouseX, int mouseY, float partialTicks) {
        if (popup == Popup.NONE) return;
        boolean hasField = popupField() != null;
        float popupWidth = 340F;
        float popupHeight = 104F + popupOptions.size() * 32F + (hasField ? 62F : 0F);
        float x = (width / layoutScale - popupWidth) / 2F;
        float y = (height / layoutScale - popupHeight) / 2F;
        RenderPrimitives.roundedRect(0F, 0F, width / layoutScale, height / layoutScale, 0F, 0x88000000);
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
        mouseX = Math.round(mouseX / layoutScale);
        mouseY = Math.round(mouseY / layoutScale);
        if (popup != Popup.NONE) {
            TextField field = popupField();
            if (field != null) {
                if (field.mouseClicked(mouseX, mouseY, button)) return;
                if (popupConfirm.mouseClicked(mouseX, mouseY, button)) return;
            }
            for (PopupOption option : popupOptions) if (option.button.mouseClicked(mouseX, mouseY, button)) return;
            popupClose.mouseClicked(mouseX, mouseY, button);
            return;
        }
        if (contains(mouseX, mouseY, panelX + 12F, panelY + HEADER_HEIGHT + 12F, 26F, 24F)) { close(); return; }
        if (search.mouseClicked(mouseX, mouseY, button)) return;
        if (busy) return;
        if (importTokens.mouseClicked(mouseX, mouseY, button)) return;
        for (Button method : methods) if (method.mouseClicked(mouseX, mouseY, button)) return;
        for (AccountRow row : rows) if (row.mouseClicked(mouseX, mouseY, button)) return;
        if (mode == Mode.MS_LOGIN && !oauthReady) {
            if (openOauth.mouseClicked(mouseX, mouseY, button) || copyOauth.mouseClicked(mouseX, mouseY, button)) return;
        }
        TextField field = activeField();
        if (field != null && field.mouseClicked(mouseX, mouseY, button)) return;
        submit.mouseClicked(mouseX, mouseY, button);
    }

    @Override protected void keyTyped(char character, int keyCode) throws java.io.IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (popup != Popup.NONE) closePopup();
            else close();
            return;
        }
        if (popup != Popup.NONE) {
            TextField field = popupField();
            if (field != null) {
                if (field.keyTyped(character, keyCode)) return;
                if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) confirmPopup();
            }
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
        float pointerX = Mouse.getEventX() * (float) width / mc.displayWidth / layoutScale;
        float pointerY = (height - Mouse.getEventY() * (float) height / mc.displayHeight - 1F) / layoutScale;
        if (popup == Popup.NONE && wheel != 0 && contains(pointerX, pointerY, listX, listY, listWidth, listHeight)) {
            scroll = Math.max(0F, Math.min(maxScroll(), scroll - wheel / 3F));
        }
    }

    @Override public boolean doesGuiPauseGame() { return false; }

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
            addPopupOption("Ravealts.com", () -> openShop(AltShopScreen.Shop.RAVEALTS));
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
        if (popup == Popup.RENAME) return renameField;
        if (popup == Popup.SKIN_URL) return skinUrl;
        return null;
    }

    private void confirmPopup() {
        if (popup == Popup.RENAME) applyRename();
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
            core.accounts().upsert(account); editing = null; status = "Logged in as " + account.username; refreshRows();
            core.accountStatus().check(account);
        } catch (IllegalArgumentException exception) { status = exception.getMessage(); }
    }

    private void loginAccount(AccountRecord account) {
        if (busy) return;
        if (TYPE_CRACKED.equals(account.type)) {
            editing = null;
            try { AccountSession.useCracked(account.username); status = "Logged in as " + account.username; core.accountStatus().check(account); }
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
        core.accounts().delete(account.id); if (editing == account) editing = null; refreshRows(); scroll = Math.min(scroll, maxScroll());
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
        lastSearch = search == null ? "" : search.getValue();
        String query = lastSearch.trim().toLowerCase(Locale.ROOT);
        accounts.sort((first, second) -> Boolean.compare(isCurrentAccount(second), isCurrentAccount(first)));
        for (AccountRecord account : accounts) {
            String name = account.username == null ? "" : account.username;
            if ((name + " " + typeLabel(account.type)).toLowerCase(Locale.ROOT).contains(query)) rows.add(new AccountRow(account));
        }
        scroll = 0F;
    }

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

    private float maxScroll() {
        return Math.max(0F, rows.size() * (ROW_HEIGHT + ROW_GAP) - ROW_GAP - listHeight);
    }

    private void fail(Throwable failure) {
        dev.myah.debug.MyahLog.enableDebugForFailure("Minecraft account action", failure);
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

    private static boolean contains(float mouseX, float mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }

    private static String typeLabel(String type) { return type == null || type.isEmpty() ? "Unknown" : type; }
    private void close() { mc.displayGuiScreen(parent == null ? new GuiMainMenu() : parent); }

    private enum Mode { COOKIE, SESSION_TOKEN, REFRESH_TOKEN, MS_LOGIN, CRACKED, ALT_SHOPS, NONE }

    private enum Popup {
        NONE, COOKIE, REFRESH_TOKEN, MS_LOGIN, CRACKED, ALT_SHOPS, PROXY_SETUP, RENAME, SKIN, SKIN_URL;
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
            UiTheme.control(x, y, width, height, 5F, contains(mouseX, mouseY), active);
            if (active) RenderPrimitives.roundedRect(x + 1F, y + 10F, 2F, height - 20F, 1F, UiTheme.ACCENT);
            renderHead();
            QuicksandFontRenderer nameFont = fonts.medium(11F);
            QuicksandFontRenderer detailFont = fonts.regular(8F);
            float textX = x + 46F;
            float textWidth = width - 116F;
            nameFont.draw(fit(account.username == null ? "Unknown" : account.username, textWidth), textX, y + 10F, UiTheme.TEXT);
            String detail = typeLabel(account.type) + "  /  "
                + (account.secondaryStatus == null || account.secondaryStatus.isEmpty() ? "Unchecked" : account.secondaryStatus);
            detailFont.draw(fit(detail, width - 60F), textX, y + 26F, UiTheme.DIM);
            String badge = active ? "ACTIVE" : "SAVED";
            UiTheme.panel(x + width - 60F, y + 9F, 50F, 16F, 4F, active ? UiTheme.ELEVATED : UiTheme.PANEL);
            detailFont.draw(badge, x + width - 35F - detailFont.width(badge) / 2F, y + 13F,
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
            if (button == 0 && contains(mouseX, mouseY)) { loginAccount(account); return true; }
            return false;
        }
    }
}
