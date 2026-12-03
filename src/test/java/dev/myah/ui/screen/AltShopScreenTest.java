package dev.myah.ui.screen;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.util.List;
import org.junit.Assert;
import org.junit.Test;

public final class AltShopScreenTest {
    @Test public void parsesStockAndOrdersLists() {
        List<AltShopScreen.ShopRow> stock = AltShopScreen.parseRows("{\"stock\":[{\"name\":\"MVP\",\"quantity\":4}]}", AltShopScreen.Page.STOCK);
        Assert.assertEquals(1, stock.size());
        Assert.assertEquals("MVP", stock.get(0).title);
        Assert.assertEquals("4", stock.get(0).details);

        List<AltShopScreen.ShopRow> orders = AltShopScreen.parseRows("{\"data\":[{\"order_id\":\"A1\",\"status\":\"paid\"}]}", AltShopScreen.Page.ORDERS);
        Assert.assertEquals(1, orders.size());
        Assert.assertEquals("A1", orders.get(0).title);
        Assert.assertEquals("paid", orders.get(0).details);
    }

    @Test public void extractsCreditsFromCommonResponseShapes() {
        Assert.assertEquals("42", AltShopScreen.extractCredits("{\"credits\":42}"));
        Assert.assertEquals("7", AltShopScreen.extractCredits("{\"data\":{\"wallet\":{\"balance\":7}}}"));
    }

    @Test public void sendsCurlForLocaltsAndABrowserAgentForTheOtherShops() {
        Assert.assertEquals("curl/8.7.1", AltShopScreen.userAgent(AltShopScreen.Shop.LOCALTS));
        Assert.assertTrue(AltShopScreen.userAgent(AltShopScreen.Shop.FERNAN).startsWith("Mozilla/5.0"));
        Assert.assertTrue(AltShopScreen.userAgent(AltShopScreen.Shop.RAVEALTS).startsWith("Mozilla/5.0"));
    }

    @Test public void mapsLocaltsApiPaths() {
        Assert.assertEquals("products", AltShopScreen.apiPath(AltShopScreen.Shop.LOCALTS, AltShopScreen.Page.STOCK));
        Assert.assertEquals("orders?page=0&size=25", AltShopScreen.apiPath(AltShopScreen.Shop.LOCALTS, AltShopScreen.Page.ORDERS));
    }

    @Test public void accountProductsDoNotRequireADocumentedTypeValue() {
        List<AltShopScreen.ShopRow> rows = AltShopScreen.parseRows(
            "{\"products\":["
                + "{\"id\":\"refresh-1\",\"name\":\"Microsoft Refresh Token\",\"description\":\"Refresh token\",\"type\":\"opaque\",\"priceInCredits\":10},"
                + "{\"id\":\"file-1\",\"name\":\"Cape\",\"type\":\"file\",\"priceInCredits\":10}]}" ,
            AltShopScreen.Page.STOCK, AltShopScreen.Shop.LOCALTS);
        Assert.assertTrue(rows.get(0).buyable);
        Assert.assertEquals("refresh-1", rows.get(0).id);
        Assert.assertFalse(rows.get(1).buyable);
    }

    @Test public void importsEveryLocaltsUsernameAndRefreshTokenPair() {
        JsonArray items = new JsonParser().parse("[{\"content\":\"PlayerOne:M.C5_one\"},{\"content\":\"PlayerTwo:M.C5_two\"}]").getAsJsonArray();
        List<AltShopScreen.LocaltsAccount> accounts = AltShopScreen.localtsAccounts(items);
        Assert.assertEquals("PlayerOne", accounts.get(0).username);
        Assert.assertEquals("M.C5_one", accounts.get(0).token);
        Assert.assertEquals("PlayerTwo", accounts.get(1).username);
    }

    @Test public void wrapsBareCookieItemContentIntoAMicrosoftAuthHeader() {
        JsonArray items = new JsonParser().parse("[{\"content\":\"M.C560_BAY.0.U.AbCdEf\"}]").getAsJsonArray();
        List<AltShopScreen.LocaltsAccount> accounts = AltShopScreen.localtsAccounts(items);
        Assert.assertEquals(1, accounts.size());
        Assert.assertEquals(AltShopScreen.TYPE_COOKIE, accounts.get(0).type);
        Assert.assertEquals("__Host-MSAAUTH=M.C560_BAY.0.U.AbCdEf", accounts.get(0).token);
    }

    @Test public void keepsUsernameAndTokenPairsAsRefreshTokenAccounts() {
        JsonArray items = new JsonParser().parse("[{\"content\":\"PlayerOne:M.C5_one\"}]").getAsJsonArray();
        Assert.assertEquals(AltShopScreen.TYPE_REFRESH, AltShopScreen.localtsAccounts(items).get(0).type);
    }

    @Test public void listsOnlyOrdersInsideTheRecentWindow() {
        long now = 1_800_000_000_000L;
        long day = 86_400_000L;
        com.google.gson.JsonObject fresh = new com.google.gson.JsonObject();
        fresh.addProperty("timestamp", now - day);
        com.google.gson.JsonObject stale = new com.google.gson.JsonObject();
        stale.addProperty("timestamp", now - day * 5L);
        Assert.assertTrue(AltShopScreen.withinOrderWindow(fresh, now));
        Assert.assertFalse(AltShopScreen.withinOrderWindow(stale, now));
    }

    @Test public void keepsUndatedOrdersRatherThanHidingThemOnAGuess() {
        Assert.assertTrue(AltShopScreen.withinOrderWindow(new com.google.gson.JsonObject(), 1_800_000_000_000L));
    }

    @Test public void waitsOnlyForDocumentedNonfinalOrderStates() {
        Assert.assertTrue(AltShopScreen.awaitingPackaging("PENDING"));
        Assert.assertTrue(AltShopScreen.awaitingPackaging("PACKAGING"));
        Assert.assertFalse(AltShopScreen.awaitingPackaging("PACKAGED"));
    }

    @Test public void readsTheDocumentedSingleOrderResponse() {
        List<AltShopScreen.ShopRow> orders = AltShopScreen.parseRows(
            "{\"success\":true,\"order-id\":\"A1\",\"status\":\"PACKAGED\",\"product-name\":\"Cookie\"}",
            AltShopScreen.Page.ORDERS, AltShopScreen.Shop.LOCALTS);
        Assert.assertEquals("A1", orders.get(0).title);
        Assert.assertEquals("PACKAGED | Cookie", orders.get(0).details);
    }

    @Test public void usesLocaltsTagsAndDisplaysDocumentedOrderFields() {
        List<AltShopScreen.ShopRow> stock = AltShopScreen.parseRows(
            "{\"products\":[{\"id\":\"refresh-1\",\"name\":\"Microsoft token\",\"type\":\"text\",\"tags\":[\"Refresh Token\"]}]}" ,
            AltShopScreen.Page.STOCK, AltShopScreen.Shop.LOCALTS);
        List<AltShopScreen.ShopRow> orders = AltShopScreen.parseRows(
            "{\"orders\":[{\"id\":\"order-1\",\"productId\":\"refresh-1\",\"productType\":\"Text\",\"timestamp\":1711720800000}]}" ,
            AltShopScreen.Page.ORDERS, AltShopScreen.Shop.LOCALTS);

        Assert.assertTrue(stock.get(0).buyable);
        Assert.assertEquals("order-1", orders.get(0).title);
        Assert.assertEquals("refresh-1 | Text | 1711720800000", orders.get(0).details);
    }
}
