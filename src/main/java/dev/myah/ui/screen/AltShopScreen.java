package dev.myah.ui.screen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.myah.api.network.HttpRequest;
import dev.myah.api.network.HttpResponse;
import dev.myah.config.AccountRecord;
import dev.myah.core.MyahCore;
import dev.myah.debug.MyahLog;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.ui.UiTheme;
import dev.myah.ui.component.Button;
import dev.myah.ui.component.TextField;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.net.URLEncoder;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

/** Shared starter UI for the supported alt shops. Network paths remain configurable per shop. */
public final class AltShopScreen extends MyahScreen {
    private final GuiScreen parent;
    private final Shop shop;
    private final MyahCore core = MyahCore.get();
    private final FontManager fonts = core.fonts();
    private final List<ShopRow> rows = new ArrayList<ShopRow>();
    private final List<Button> buyButtons = new ArrayList<Button>();
    private final Button[] tabs = new Button[2];
    private Button back;
    private Button refresh;
    private Button settings;
    private Button saveSettings;
    private Button cancelSettings;
    private TextField baseUrl;
    private TextField apiKey;
    private Page page = Page.STOCK;
    private boolean settingsOpen;
    private boolean loading;
    private float scroll;
    private float listX, listY, listWidth, listHeight;
    private String status = "";
    private String credits = "";
    private boolean purchaseBusy;
    /** Re-issued after a rejected key is replaced; it reads the key again rather than reusing it. */
    private Runnable pendingRetry;
    private String rejectedKey = "";
    private boolean awaitingNewKey;
    private Button previousPage;
    private Button nextPage;
    private int orderPage;
    private int orderTotalPages = 1;

    public AltShopScreen(GuiScreen parent, Shop shop) {
        this.parent = parent;
        this.shop = shop;
    }

    @Override public void initGui() {
        super.initGui();
        Keyboard.enableRepeatEvents(true);
        back = new Button(fonts, "Back", this::close);
        refresh = new Button(fonts, "Refresh", this::loadPage);
        settings = new Button(fonts, "\u2699", () -> settingsOpen = true);
        tabs[0] = new Button(fonts, "Stock", () -> selectPage(Page.STOCK), () -> page == Page.STOCK);
        tabs[1] = new Button(fonts, "Orders", () -> selectPage(Page.ORDERS), () -> page == Page.ORDERS);
        previousPage = new Button(fonts, "\u2039", () -> stepOrderPage(-1));
        nextPage = new Button(fonts, "\u203a", () -> stepOrderPage(1));
        saveSettings = new Button(fonts, "Save", this::saveSettings).primary();
        cancelSettings = new Button(fonts, "Cancel", this::cancelSettings).ghost();
        baseUrl = new TextField(fonts, "Shop API base URL", false);
        apiKey = new TextField(fonts, "Shop API key", true);
        loadSettingsFields();
        loadPage();
    }

    @Override public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        super.onGuiClosed();
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawMyahBackground();
        float panelWidth = Math.min(680F, width - 16F);
        float panelHeight = Math.min(420F, height - 16F);
        float x = (width - panelWidth) / 2F;
        float y = (height - panelHeight) / 2F;
        UiTheme.window(x, y, panelWidth, panelHeight);
        fonts.medium(18).draw(shop.displayName, x + 24F, y + 19F, UiTheme.TEXT);
        String summary = shop.domain + "  |  " + (status.isEmpty() ? "API not configured" : status)
            + (credits.isEmpty() ? "" : "  |  Credits: " + credits);
        fonts.regular(9).draw(fit(summary, panelWidth - 130F), x + 24F, y + 45F, UiTheme.MUTED);
        settings.bounds(x + panelWidth - 116F, y + 17F, 28F, 25F).render(mouseX, mouseY, partialTicks);
        back.bounds(x + panelWidth - 82F, y + 17F, 58F, 25F).render(mouseX, mouseY, partialTicks);
        UiTheme.divider(x + 24F, y + 68F, panelWidth - 48F);

        float tabY = y + 82F;
        float tabWidth = 78F;
        tabs[0].bounds(x + 24F, tabY, tabWidth, 25F).render(mouseX, mouseY, partialTicks);
        tabs[1].bounds(x + 108F, tabY, tabWidth, 25F).render(mouseX, mouseY, partialTicks);
        if (pagingVisible()) {
            previousPage.bounds(x + panelWidth - 230F, tabY, 30F, 25F).render(mouseX, mouseY, partialTicks);
            nextPage.bounds(x + panelWidth - 152F, tabY, 30F, 25F).render(mouseX, mouseY, partialTicks);
            String label = (orderPage + 1) + " / " + orderTotalPages;
            fonts.regular(9).draw(label, x + panelWidth - 196F + (44F - fonts.regular(9).width(label)) / 2F,
                tabY + (25F - fonts.regular(9).height()) / 2F, UiTheme.MUTED);
        }
        refresh.bounds(x + panelWidth - 112F, tabY, 88F, 25F).render(mouseX, mouseY, partialTicks);
        listX = x + 24F;
        listY = y + 118F;
        listWidth = panelWidth - 48F;
        listHeight = panelHeight - 148F;
        drawRows(mouseX, mouseY, partialTicks);
        if (settingsOpen) drawSettings(mouseX, mouseY, partialTicks);
    }

    private void drawRows(int mouseX, int mouseY, float partialTicks) {
        UiTheme.panel(listX, listY, listWidth, listHeight, 6F, UiTheme.PANEL);
        float contentX = listX + 8F;
        float contentY = listY + 8F;
        float contentWidth = listWidth - 16F;
        float contentHeight = listHeight - 16F;
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        RenderPrimitives.scissor(contentX, contentY, contentWidth, contentHeight);
        for (int i = 0; i < rows.size(); i++) {
            ShopRow row = rows.get(i);
            float rowY = contentY + i * 43F - scroll;
            if (rowY + 39F < contentY || rowY > contentY + contentHeight) continue;
            UiTheme.control(contentX, rowY, contentWidth, 39F, 5F, false);
            boolean hasAction = i < buyButtons.size() && buyButtons.get(i) != null;
            float textWidth = hasAction ? contentWidth - 82F : contentWidth - 18F;
            fonts.medium(10).draw(fit(row.title, textWidth), contentX + 9F, rowY + 7F, UiTheme.TEXT);
            fonts.regular(9).draw(fit(row.details, textWidth), contentX + 9F, rowY + 23F, UiTheme.MUTED);
            if (hasAction) {
                buyButtons.get(i).bounds(contentX + contentWidth - 66F, rowY + 6F, 57F, 27F).render(mouseX, mouseY, partialTicks);
            }
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        float maximum = maxScroll();
        if (maximum > 0F) {
            float thumbHeight = Math.max(14F, contentHeight * contentHeight / (rows.size() * 43F));
            float thumbY = contentY + (contentHeight - thumbHeight) * scroll / maximum;
            RenderPrimitives.roundedRect(contentX + contentWidth - 2F, contentY, 2F, contentHeight, 1F, UiTheme.DIVIDER);
            RenderPrimitives.roundedRect(contentX + contentWidth - 2F, thumbY, 2F, thumbHeight, 1F, 0x669CA3AD);
        }
    }

    private void drawSettings(int mouseX, int mouseY, float partialTicks) {
        RenderPrimitives.roundedRect(0F, 0F, width, height, 0F, 0x66000000);
        float popupWidth = Math.min(430F, width - 24F);
        float popupHeight = 178F;
        float x = (width - popupWidth) / 2F;
        float y = (height - popupHeight) / 2F;
        UiTheme.window(x, y, popupWidth, popupHeight);
        fonts.medium(14).draw(shop.displayName + " Settings", x + 20F, y + 18F, UiTheme.TEXT);
        fonts.regular(9).draw(awaitingNewKey
            ? "The shop rejected that key. Enter a new one to retry."
            : "API keys stay local to this client.", x + 20F, y + 40F, awaitingNewKey ? UiTheme.TEXT : UiTheme.MUTED);
        baseUrl.bounds(x + 20F, y + 57F, popupWidth - 40F, 27F).render(mouseX, mouseY, partialTicks);
        apiKey.bounds(x + 20F, y + 91F, popupWidth - 40F, 27F).render(mouseX, mouseY, partialTicks);
        saveSettings.bounds(x + 20F, y + 136F, (popupWidth - 46F) / 2F, 26F).render(mouseX, mouseY, partialTicks);
        cancelSettings.bounds(x + 26F + (popupWidth - 46F) / 2F, y + 136F, (popupWidth - 46F) / 2F, 26F).render(mouseX, mouseY, partialTicks);
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button) throws java.io.IOException {
        super.mouseClicked(mouseX, mouseY, button);
        if (settingsOpen) {
            if (baseUrl.mouseClicked(mouseX, mouseY, button) || apiKey.mouseClicked(mouseX, mouseY, button)) return;
            if (saveSettings.mouseClicked(mouseX, mouseY, button) || cancelSettings.mouseClicked(mouseX, mouseY, button)) return;
            return;
        }
        if (back.mouseClicked(mouseX, mouseY, button) || settings.mouseClicked(mouseX, mouseY, button)) return;
        if (pagingVisible() && (previousPage.mouseClicked(mouseX, mouseY, button) || nextPage.mouseClicked(mouseX, mouseY, button))) return;
        if (tabs[0].mouseClicked(mouseX, mouseY, button) || tabs[1].mouseClicked(mouseX, mouseY, button) || refresh.mouseClicked(mouseX, mouseY, button)) return;
        for (Button buyButton : buyButtons) if (buyButton != null && buyButton.mouseClicked(mouseX, mouseY, button)) return;
    }

    @Override protected void keyTyped(char character, int keyCode) throws java.io.IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (settingsOpen) cancelSettings();
            else close();
            return;
        }
        if (settingsOpen && (baseUrl.keyTyped(character, keyCode) || apiKey.keyTyped(character, keyCode))) return;
        super.keyTyped(character, keyCode);
    }

    @Override public void handleMouseInput() throws java.io.IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (!settingsOpen && wheel != 0) scroll = Math.max(0F, Math.min(maxScroll(), scroll - wheel / 3F));
    }

    @Override public boolean doesGuiPauseGame() { return false; }

    private void selectPage(Page selected) {
        if (page == selected) return;
        page = selected;
        scroll = 0F;
        orderPage = 0;
        orderTotalPages = 1;
        loadPage();
    }

    private boolean pagingVisible() {
        return isLocalts() && page == Page.ORDERS && orderTotalPages > 1 && !settingsOpen;
    }

    private void stepOrderPage(int delta) {
        if (loading) return;
        int next = Math.max(0, Math.min(orderTotalPages - 1, orderPage + delta));
        if (next == orderPage) return;
        orderPage = next;
        scroll = 0F;
        loadPage();
    }

    /** Localts pages its order list, so the request carries the page the user is viewing. */
    private String requestPath() {
        if (isLocalts() && page == Page.ORDERS) return "orders?page=" + orderPage + "&size=25";
        return apiPath(shop, page);
    }

    private void loadPage() {
        if (loading) return;
        String key = apiKey.getValue().trim();
        String root = baseUrl.getValue().trim();
        loadCredits();
        if (key.isEmpty()) {
            rows.clear();
            buyButtons.clear();
            rows.add(new ShopRow("No " + page.label.toLowerCase() + " loaded", "Open \u2699 Settings and add this shop's API key."));
            status = "API key required";
            return;
        }
        if (root.isEmpty()) {
            status = "API base URL required";
            return;
        }
        loading = true;
        status = "Loading " + page.label.toLowerCase() + "...";
        String url = root.replaceAll("/+$", "") + "/" + requestPath();
        logRequest(page.label.toLowerCase(Locale.ROOT), "GET", url);
        HttpRequest request = authenticatedGet(url, key);
        core.http().execute(request).whenComplete((response, failure) -> mc.addScheduledTask(() -> finishLoad(response, failure)));
    }

    private void loadCredits() {
        if (!isLocalts()) return;
        String key = apiKey.getValue().trim();
        String root = baseUrl.getValue().trim();
        if (key.isEmpty() || root.isEmpty()) {
            credits = "";
            return;
        }
        logRequest("credits", "GET", root.replaceAll("/+$", "") + "/me");
        core.http().execute(authenticatedGet(root.replaceAll("/+$", "") + "/me", currentKey()))
            .whenComplete((response, failure) -> mc.addScheduledTask(() -> finishCredits(response, failure)));
    }

    private void finishCredits(HttpResponse response, Throwable failure) {
        logResponse("credits", response, failure);
        if (handleKeyRejection(response, this::loadPage)) { credits = "Unavailable"; return; }
        if (failure != null || response == null || response.getStatusCode() < 200 || response.getStatusCode() >= 300) {
            credits = "Unavailable";
            return;
        }
        String value = extractCredits(response.getBody());
        credits = value.isEmpty() ? "Unavailable" : value;
    }

    private void finishLoad(HttpResponse response, Throwable failure) {
        loading = false;
        logResponse(page.label.toLowerCase(Locale.ROOT), response, failure);
        if (failure != null) {
            Throwable current = failure;
            while ((current instanceof CompletionException || current instanceof java.util.concurrent.ExecutionException) && current.getCause() != null) current = current.getCause();
            status = current.getMessage() == null ? "Request failed" : current.getMessage();
            return;
        }
        if (handleKeyRejection(response, this::loadPage)) return;
        if (response.getStatusCode() < 200 || response.getStatusCode() >= 300) {
            status = "Request failed (HTTP " + response.getStatusCode() + ")" + serverMessage(response);
            return;
        }
        try {
            rows.clear();
            buyButtons.clear();
            JsonElement root = new JsonParser().parse(response.getBody());
            if (root.isJsonObject() && root.getAsJsonObject().has("success") && !root.getAsJsonObject().get("success").getAsBoolean()) {
                status = page.label + " failed: " + first(root.getAsJsonObject(), "error", "message");
            MyahLog.debug("altshop " + shop.domain + ' ' + page.label.toLowerCase(Locale.ROOT) + " reported success=false");
                return;
            }
            if (isLocalts() && page == Page.ORDERS && root.isJsonObject()) {
                JsonObject envelope = root.getAsJsonObject();
                if (envelope.has("totalPages") && envelope.get("totalPages").isJsonPrimitive()) {
                    orderTotalPages = Math.max(1, envelope.get("totalPages").getAsInt());
                    if (orderPage >= orderTotalPages) orderPage = orderTotalPages - 1;
                }
            }
            String responseCredits = extractCredits(root);
            if (!responseCredits.isEmpty()) credits = responseCredits;
            JsonArray values = array(root, page == Page.STOCK ? new String[] {"stock", "products", "items", "data"} : new String[] {"orders", "data", "items"});
            boolean filterOrders = isLocalts() && page == Page.ORDERS;
            long now = System.currentTimeMillis();
            int skippedOldOrders = 0;
            for (JsonElement value : values) {
                if (!value.isJsonObject()) continue;
                JsonObject entry = value.getAsJsonObject();
                if (filterOrders && !withinOrderWindow(entry, now)) { skippedOldOrders++; continue; }
                ShopRow row = row(entry, shop, page);
                rows.add(row);
                buyButtons.add(row.buyable ? new Button(fonts, "Buy", () -> buy(row)).primary()
                    : isLocalts() && page == Page.ORDERS && !row.id.isEmpty() ? new Button(fonts, "Open", () -> loadOrder(row.id)) : null);
            }
            if (skippedOldOrders > 0) {
                // Newest first, so everything past this point is older than the window too.
                orderTotalPages = orderPage + 1;
                MyahLog.debug("altshop " + shop.domain + " hid " + skippedOldOrders
                    + " order(s) older than " + ORDER_WINDOW_DAYS + " days");
            }
            if (rows.isEmpty()) {
                rows.add(new ShopRow("No " + page.label.toLowerCase(), filterOrders
                    ? "No orders in the last " + ORDER_WINDOW_DAYS + " days."
                    : "The shop returned no entries."));
                buyButtons.add(null);
            }
            status = "Loaded " + rows.size() + " " + page.label.toLowerCase();
            MyahLog.debug("altshop " + shop.domain + " parsed " + rows.size() + " " + page.label.toLowerCase(Locale.ROOT)
                + (isLocalts() && page == Page.ORDERS ? " (page " + (orderPage + 1) + " of " + orderTotalPages + ')' : ""));
            scroll = Math.min(scroll, maxScroll());
        } catch (Exception exception) {
            MyahLog.debug("altshop " + shop.domain + " could not parse the " + page.label.toLowerCase(Locale.ROOT)
                + " response: " + exception.getClass().getSimpleName());
            rows.clear();
            buyButtons.clear();
            rows.add(new ShopRow("Invalid shop response", "Expected a JSON list from /" + requestPath() + "."));
            buyButtons.add(null);
            status = "Invalid response";
        }
    }

    static List<ShopRow> parseRows(String body, Page page) {
        return parseRows(body, page, null);
    }

    static List<ShopRow> parseRows(String body, Page page, Shop shop) {
        List<ShopRow> result = new ArrayList<ShopRow>();
        JsonElement root = new JsonParser().parse(body == null ? "{}" : body);
        JsonArray values = array(root, page == Page.STOCK ? new String[] {"stock", "products", "items", "data"} : new String[] {"orders", "data", "items"});
        for (JsonElement value : values) if (value.isJsonObject()) result.add(row(value.getAsJsonObject(), shop, page));
        if (result.isEmpty() && shop == Shop.LOCALTS && page == Page.ORDERS && root.isJsonObject()
            && !first(root.getAsJsonObject(), "order-id", "id").isEmpty()) result.add(row(root.getAsJsonObject(), shop, page));
        return result;
    }

    static String extractCredits(String body) {
        try { return extractCredits(new JsonParser().parse(body == null ? "{}" : body)); }
        catch (Exception ignored) { return ""; }
    }

    static String apiPath(Shop shop, Page page) {
        if (shop == Shop.LOCALTS) return page == Page.STOCK ? "products" : "orders?page=0&size=25";
        return page.path;
    }

    private static String extractCredits(JsonElement root) {
        if (root == null || !root.isJsonObject()) return "";
        JsonObject object = root.getAsJsonObject();
        for (String key : new String[] {"credits", "credit_balance", "creditBalance", "balance", "wallet_balance", "walletBalance"}) {
            if (object.has(key) && object.get(key).isJsonPrimitive()) return object.get(key).getAsString();
        }
        for (String key : new String[] {"data", "user", "account", "wallet"}) {
            if (object.has(key)) {
                String value = extractCredits(object.get(key));
                if (!value.isEmpty()) return value;
            }
        }
        return "";
    }

    private static JsonArray array(JsonElement root, String[] keys) {
        if (root != null && root.isJsonArray()) return root.getAsJsonArray();
        if (root != null && root.isJsonObject()) {
            JsonObject object = root.getAsJsonObject();
            for (String key : keys) if (object.has(key) && object.get(key).isJsonArray()) return object.getAsJsonArray(key);
        }
        return new JsonArray();
    }

    private static ShopRow row(JsonObject value, Shop shop, Page page) {
        String title = first(value, "name", "product", "item", "title", "id", "order_id", "order-id");
        String id = first(value, "id", "order-id", "productId", "product_id");
        String price = first(value, "priceInCredits", "priceCredits", "price");
        String stock = first(value, "stock", "quantity", "available");
        String details = price.isEmpty() ? first(value, "status", "productType", "stock", "quantity", "available", "created_at")
            : price + " credits" + (stock.isEmpty() ? "" : " · " + stock + " in stock");
        if (shop == Shop.LOCALTS && page == Page.ORDERS) {
            details = first(value, "status", "product-name", "productId", "product_id");
            String product = first(value, "product-name", "productId", "product_id");
            if (!product.isEmpty() && !product.equals(details)) details += (details.isEmpty() ? "" : " | ") + product;
            String type = first(value, "productType", "type");
            String timestamp = first(value, "timestamp");
            if (!type.isEmpty()) details += (details.isEmpty() ? "" : " | ") + type;
            if (!timestamp.isEmpty()) details += (details.isEmpty() ? "" : " | ") + timestamp;
        }
        if (title.isEmpty()) title = "Entry";
        if (details.isEmpty()) details = value.toString();
        return new ShopRow(title, details, id, shop == Shop.LOCALTS && page == Page.STOCK && isRefreshTokenProduct(value));
    }

    static boolean isRefreshTokenProduct(JsonObject value) {
        StringBuilder text = new StringBuilder(first(value, "name") + " " + first(value, "description") + " " + first(value, "category"));
        if (value.has("tags") && value.get("tags").isJsonArray()) {
            for (JsonElement tag : value.getAsJsonArray("tags")) if (tag.isJsonPrimitive()) text.append(' ').append(tag.getAsString());
        }
        String normalized = text.toString().toLowerCase(Locale.ROOT);
        return normalized.contains("refresh") && normalized.contains("token");
    }

    /**
     * Debug tracing for shop traffic. Request bodies and response bodies are deliberately never
     * logged: a packaged order carries live account tokens. Only the key's presence is recorded.
     */
    private void logRequest(String label, String method, String url) {
        MyahLog.debug("altshop " + shop.domain + ' ' + label + " -> " + method + ' ' + url
            + " (key " + (currentKey().isEmpty() ? "absent" : "present, " + currentKey().length() + " chars") + ')');
    }

    private void logResponse(String label, HttpResponse response, Throwable failure) {
        if (failure != null) {
            MyahLog.debug("altshop " + shop.domain + ' ' + label + " <- transport failure: " + requestError(failure));
            return;
        }
        if (response == null) {
            MyahLog.debug("altshop " + shop.domain + ' ' + label + " <- no response");
            return;
        }
        MyahLog.debug("altshop " + shop.domain + ' ' + label + " <- HTTP " + response.getStatusCode()
            + " in " + response.getLatencyMs() + "ms, "
            + (response.getBody() == null ? 0 : response.getBody().length()) + " body chars");
        // Only failures are echoed. A successful packaged order carries live account tokens.
        if (response.getStatusCode() >= 400) {
            MyahLog.debug("altshop " + shop.domain + ' ' + label + " error body: " + snippet(response.getBody()));
        }
    }

    private static String snippet(String body) {
        if (body == null || body.isEmpty()) return "<empty>";
        String collapsed = body.replaceAll("\\s+", " ").trim();
        return collapsed.length() <= 240 ? collapsed : collapsed.substring(0, 240) + "...";
    }

    /** Localts always answers with a JSON envelope; anything else came from an edge, not the API. */
    private static boolean apiEnvelope(HttpResponse response) {
        String body = response.getBody();
        if (body == null) return false;
        String trimmed = body.trim();
        return trimmed.startsWith("{") || trimmed.startsWith("[");
    }

    /** The documented error field, so a refusal reason reaches the user instead of a bare code. */
    private static String serverMessage(HttpResponse response) {
        try {
            JsonElement root = new JsonParser().parse(response.getBody() == null ? "{}" : response.getBody());
            if (root.isJsonObject()) {
                String message = first(root.getAsJsonObject(), "error", "message", "detail");
                if (!message.isEmpty()) return ": " + message;
            }
        } catch (Exception ignored) { }
        return "";
    }

    private String currentKey() { return apiKey.getValue().trim(); }

    private String currentRoot() { return baseUrl.getValue().trim().replaceAll("/+$", ""); }

    /**
     * Opens the settings prompt when the shop refuses the key. Localts documents 401 for a missing
     * or invalid key and 403 for an order owned by a different key; both are fixed by entering
     * another key. The retry runs only once a different key has been saved, so a rejected key is
     * never sent a second time.
     */
    private boolean handleKeyRejection(HttpResponse response, Runnable retry) {
        if (!isLocalts() || response == null) return false;
        int code = response.getStatusCode();
        if (code != 401 && code != 403) return false;
        loading = false;
        purchaseBusy = false;
        if (!apiEnvelope(response)) {
            // An HTML or empty body means something in front of Localts rejected us, so a new key
            // would not help and prompting for one would loop forever.
            status = "Blocked before reaching the Localts API (HTTP " + code + ")";
            MyahLog.warn("altshop " + shop.domain + " was blocked upstream with HTTP " + code
                + "; body: " + snippet(response.getBody()));
            return true;
        }
        MyahLog.debug("altshop " + shop.domain + " refused the key with HTTP " + code
            + (awaitingNewKey ? "; already waiting for a replacement" : "; prompting for a replacement"));
        if (awaitingNewKey) return true;
        awaitingNewKey = true;
        rejectedKey = currentKey();
        pendingRetry = retry;
        apiKey.setValue("");
        apiKey.focus();
        settingsOpen = true;
        status = code == 401
            ? "Localts rejected the API key (HTTP 401)"
            : "That order belongs to a different API key (HTTP 403)";
        return true;
    }

    private void clearKeyPrompt() {
        awaitingNewKey = false;
        pendingRetry = null;
        rejectedKey = "";
    }

    /**
     * Shop storefronts sit behind edge filters that reject the client's own agent string, so shop
     * traffic identifies as a browser. Localts serves its API to curl instead. Other providers keep
     * the honest myah agent.
     */
    private static final String BROWSER_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) "
            + "Chrome/140.0.0.0 Safari/537.36";
    private static final String CURL_USER_AGENT = "curl/8.7.1";

    static String userAgent(Shop shop) { return shop == Shop.LOCALTS ? CURL_USER_AGENT : BROWSER_USER_AGENT; }

    private HttpRequest authenticatedGet(String url, String key) {
        return browserHeaders(HttpRequest.get(url), key);
    }

    private HttpRequest authenticatedPost(String url, String key) {
        return browserHeaders(HttpRequest.post(url, ""), key);
    }

    private HttpRequest browserHeaders(HttpRequest request, String key) {
        request.header("X-API-Key", key)
            .header("User-Agent", userAgent(shop))
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Origin", "https://" + shop.domain)
            .header("Referer", "https://" + shop.domain + '/');
        return isLocalts() ? request : request.header("Authorization", "Bearer " + key);
    }

    private void buy(final ShopRow row) {
        if (purchaseBusy || loading || !isLocalts() || !row.buyable || row.id.isEmpty()) return;
        if (currentKey().isEmpty() || currentRoot().isEmpty()) {
            status = "API key and base URL required";
            return;
        }
        purchaseBusy = true;
        status = "Buying account...";
        String purchaseUrl = currentRoot() + "/products/" + encode(row.id) + "/purchase?amount=1";
        logRequest("purchase " + row.id, "POST", purchaseUrl);
        HttpRequest request = authenticatedPost(purchaseUrl, currentKey());
        core.http().execute(request).whenComplete((response, failure) -> mc.addScheduledTask(() -> finishPurchase(response, failure, row)));
    }

    private void finishPurchase(HttpResponse response, Throwable failure, final ShopRow row) {
        logResponse("purchase " + row.id, response, failure);
        if (failure != null || response == null) {
            purchaseBusy = false;
            status = requestError(failure);
            return;
        }
        // A 403 means the shop never processed the order, so retrying cannot double spend.
        if (handleKeyRejection(response, () -> buy(row))) return;
        if (response.getStatusCode() < 200 || response.getStatusCode() >= 300) {
            purchaseBusy = false;
            status = "Purchase failed (HTTP " + response.getStatusCode() + ")" + serverMessage(response);
            return;
        }
        try {
            JsonObject object = new JsonParser().parse(response.getBody()).getAsJsonObject();
            if (object.has("success") && !object.get("success").getAsBoolean()) {
                purchaseBusy = false;
                status = "Purchase failed: " + first(object, "error", "message");
                return;
            }
            String orderId = first(object, "orderId", "order-id", "id");
            MyahLog.debug("altshop " + shop.domain + " purchase returned order " + (orderId.isEmpty() ? "<none>" : orderId));
            if (orderId.isEmpty()) {
                purchaseBusy = false;
                status = "Purchase failed: no order ID returned";
                return;
            }
            status = "Order created; loading it...";
            loadOrder(orderId, currentRoot());
        } catch (Exception exception) {
            purchaseBusy = false;
            status = "Invalid purchase response";
        }
    }

    private void loadOrder(final String orderId) {
        if (purchaseBusy || loading || !isLocalts() || orderId.isEmpty()) return;
        if (currentKey().isEmpty() || currentRoot().isEmpty()) {
            status = "API key and base URL required";
            return;
        }
        purchaseBusy = true;
        status = "Loading order...";
        loadOrder(orderId, currentRoot());
    }

    private void loadOrder(final String orderId, String root) {
        logRequest("order " + orderId, "GET", root + "/orders/get-order?id=" + encode(orderId));
        core.http().execute(authenticatedGet(root + "/orders/get-order?id=" + encode(orderId), currentKey()))
            .whenComplete((response, failure) -> mc.addScheduledTask(() -> finishOrder(response, failure, orderId)));
    }

    private void finishOrder(HttpResponse response, Throwable failure, final String orderId) {
        logResponse("order " + orderId, response, failure);
        if (failure != null || response == null) {
            purchaseBusy = false;
            status = requestError(failure);
            return;
        }
        if (handleKeyRejection(response, () -> reloadOrder(orderId))) return;
        if (response.getStatusCode() < 200 || response.getStatusCode() >= 300) {
            purchaseBusy = false;
            status = "Order lookup failed (HTTP " + response.getStatusCode() + ")" + serverMessage(response);
            return;
        }
        try {
            JsonObject object = new JsonParser().parse(response.getBody()).getAsJsonObject();
            if (object.has("success") && !object.get("success").getAsBoolean()) {
                purchaseBusy = false;
                status = "Order lookup failed: " + first(object, "error", "message");
                return;
            }
            String orderStatus = first(object, "status").toUpperCase(Locale.ROOT);
            MyahLog.debug("altshop " + shop.domain + " order " + orderId + " status "
                + (orderStatus.isEmpty() ? "<none>" : orderStatus));
            if (awaitingPackaging(orderStatus)) {
                status = "Order " + orderId + " is " + orderStatus.toLowerCase(Locale.ROOT) + "; waiting for packaging...";
                core.executor().scheduler().schedule(new Runnable() {
                    @Override public void run() {
                        mc.addScheduledTask(() -> loadOrder(orderId, currentRoot()));
                    }
                }, 1500L, TimeUnit.MILLISECONDS);
                return;
            }
            if (!"PACKAGED".equals(orderStatus)) {
                purchaseBusy = false;
                status = "Order " + orderId + " returned an unknown status";
                return;
            }
            List<LocaltsAccount> accounts = localtsAccounts(array(object, new String[] {"items"}));
            if (accounts.isEmpty()) {
                purchaseBusy = false;
                status = "Packaged order contained no refresh tokens";
                return;
            }
            MyahLog.debug("altshop " + shop.domain + " order " + orderId + " packaged " + accounts.size() + " item(s)");
            int added = 0;
            for (LocaltsAccount account : accounts) if (importLocaltsAccount(account)) added++;
            purchaseBusy = false;
            status = added > 0 ? "Added " + added + " refresh token" + (added == 1 ? "" : "s") + " to Accounts"
                : "Refresh tokens already in Accounts";
            loadCredits();
        } catch (Exception exception) {
            purchaseBusy = false;
            status = "Invalid order response";
        }
    }

    private boolean importLocaltsAccount(LocaltsAccount imported) {
        for (AccountRecord account : core.accounts().list()) if (imported.token.equals(account.secret)) return false;
        // A cookie item carries no username; the first successful login fills the real one in.
        String label = imported.username.isEmpty() ? "Localts account" : imported.username;
        core.accounts().upsert(new AccountRecord(label, "", imported.type, imported.token));
        return true;
    }

    static final String TYPE_REFRESH = "Refresh Token";
    static final String TYPE_COOKIE = "Cookie File";

    /**
     * Reads the items of a packaged order. Token products arrive as "username:token"; cookie
     * products arrive as a bare MSAAUTH token, which is wrapped into a cookie header so the
     * existing cookie login path accepts it.
     */
    static List<LocaltsAccount> localtsAccounts(JsonArray items) {
        List<LocaltsAccount> accounts = new ArrayList<LocaltsAccount>();
        for (JsonElement item : items) if (item.isJsonObject()) {
            String content = first(item.getAsJsonObject(), "content").trim();
            if (content.isEmpty()) continue;
            int separator = content.indexOf(':');
            if (separator > 0 && separator < content.length() - 1) {
                String username = content.substring(0, separator).trim();
                String token = content.substring(separator + 1).trim();
                if (username.matches("[A-Za-z0-9_]{1,16}") && !token.isEmpty()) {
                    accounts.add(new LocaltsAccount(username, token, TYPE_REFRESH));
                    continue;
                }
            }
            String header = content.contains("=") ? content : "__Host-MSAAUTH=" + content;
            accounts.add(new LocaltsAccount("", header, TYPE_COOKIE));
        }
        return accounts;
    }

    static final int ORDER_WINDOW_DAYS = 2;
    private static final long ORDER_WINDOW_MS = TimeUnit.DAYS.toMillis(ORDER_WINDOW_DAYS);

    /**
     * True when an order is recent enough to list. Localts timestamps are Unix milliseconds; an
     * order with no usable timestamp stays visible rather than being hidden on a guess.
     */
    static boolean withinOrderWindow(JsonObject order, long now) {
        String raw = first(order, "timestamp", "createdAt", "created_at").trim();
        if (raw.isEmpty()) return true;
        try {
            long value = Long.parseLong(raw);
            if (value <= 0L) return true;
            if (value < 100000000000L) value *= 1000L;
            return now - value <= ORDER_WINDOW_MS;
        } catch (NumberFormatException ignored) {
            return true;
        }
    }

    static boolean awaitingPackaging(String status) {
        return "PENDING".equals(status) || "PACKAGING".equals(status);
    }

    private static String encode(String value) {
        try { return URLEncoder.encode(value, "UTF-8").replace("+", "%20"); }
        catch (Exception ignored) { return value; }
    }

    private static String requestError(Throwable failure) {
        Throwable current = failure;
        while ((current instanceof CompletionException || current instanceof java.util.concurrent.ExecutionException) && current.getCause() != null) current = current.getCause();
        return current == null || current.getMessage() == null ? "Request failed" : current.getMessage();
    }

    private boolean isLocalts() { return shop == Shop.LOCALTS; }

    private static String first(JsonObject object, String... keys) {
        for (String key : keys) if (object.has(key) && !object.get(key).isJsonNull()) return object.get(key).getAsString();
        return "";
    }

    private void loadSettingsFields() {
        String savedBase = core.credentials().get(shop.credentialPrefix + "-base-url").value;
        String savedKey = core.credentials().get(shop.credentialPrefix + "-api-key").value;
        if (isLocalts() && "https://localts.store/api".equals(savedBase)) savedBase = "";
        baseUrl.setValue(savedBase.isEmpty() ? shop.defaultBaseUrl : savedBase);
        apiKey.setValue(savedKey);
    }

    private void saveSettings() {
        if (awaitingNewKey && currentKey().isEmpty()) {
            status = "Enter the replacement API key";
            return;
        }
        if (awaitingNewKey && currentKey().equals(rejectedKey)) {
            status = "That is the rejected key; enter a different one";
            return;
        }
        core.credentials().setSecret(shop.credentialPrefix + "-base-url", baseUrl.getValue());
        core.credentials().setSecret(shop.credentialPrefix + "-api-key", apiKey.getValue());
        settingsOpen = false;
        Runnable retry = awaitingNewKey ? pendingRetry : null;
        MyahLog.debug("altshop " + shop.domain + " saved a new key; "
            + (retry == null ? "reloading the current page" : "replaying the rejected request"));
        clearKeyPrompt();
        status = "Settings saved";
        if (retry != null) retry.run(); else loadPage();
    }

    private void cancelSettings() {
        clearKeyPrompt();
        loadSettingsFields();
        settingsOpen = false;
    }

    /** Order polling restarts through the normal entry point so it re-reads the saved key. */
    private void reloadOrder(String orderId) {
        purchaseBusy = false;
        loadOrder(orderId);
    }

    private float maxScroll() { return Math.max(0F, rows.size() * 43F - Math.max(10F, listHeight - 16F)); }

    private String fit(String value, float maxWidth) {
        dev.myah.render.font.QuicksandFontRenderer font = fonts.regular(9);
        if (font.width(value) <= maxWidth) return value;
        int end = value.length();
        while (end > 0 && font.width(value.substring(0, end) + "...") > maxWidth) end--;
        return value.substring(0, end) + "...";
    }

    private void close() { mc.displayGuiScreen(parent); }

    enum Page {
        STOCK("Stock", "stock"), ORDERS("Orders", "orders");
        private final String label;
        private final String path;
        Page(String label, String path) { this.label = label; this.path = path; }
    }

    public enum Shop {
        FERNAN("Fernan.club", "fernan.club", "https://fernan.club/api", "altshop-fernan"),
        LOCALTS("Localts.store", "localts.store", "https://localts.store/v1", "altshop-localts"),
        RAVEALTS("Ravealts.com", "ravealts.com", "https://ravealts.com/api", "altshop-ravealts");
        private final String displayName;
        private final String domain;
        private final String defaultBaseUrl;
        private final String credentialPrefix;
        Shop(String displayName, String domain, String defaultBaseUrl, String credentialPrefix) {
            this.displayName = displayName;
            this.domain = domain;
            this.defaultBaseUrl = defaultBaseUrl;
            this.credentialPrefix = credentialPrefix;
        }
    }

    static final class ShopRow {
        final String title;
        final String details;
        final String id;
        final boolean buyable;
        ShopRow(String title, String details) { this(title, details, "", false); }
        ShopRow(String title, String details, String id, boolean buyable) {
            this.title = title; this.details = details; this.id = id; this.buyable = buyable;
        }
    }

    static final class LocaltsAccount {
        final String username;
        final String token;
        final String type;
        LocaltsAccount(String username, String token, String type) {
            this.username = username; this.token = token; this.type = type;
        }
    }
}
