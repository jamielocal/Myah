package dev.myah.config;

import com.google.gson.Gson;
import java.util.Arrays;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class MyahConfigTest {
    @Test public void adoptsBundledReleaseTrustOnlyForAnEmptyLegacyFeed() {
        MyahConfig config = new MyahConfig();
        config.updates.manifestUrl = "";
        config.updates.publicKeyPem = "";
        config.migrate();
        assertEquals(dev.myah.update.ReleaseTrust.MANIFEST_URL, config.updates.manifestUrl);
        assertTrue(config.updates.publicKeyPem.startsWith("-----BEGIN PUBLIC KEY-----"));
        assertFalse(config.updates.enabled);
        config.updates.manifestUrl = "https://custom.example/updates";
        config.updates.publicKeyPem = "custom-pinned-key";
        config.migrate();
        assertEquals("custom-pinned-key", config.updates.publicKeyPem);
        assertEquals("https://custom.example/updates", config.updates.manifestUrl);
    }

    @Test public void observerPortDefaultsPreserveSourceAlertOptionsAndOldCheckPreferences() {
        MyahConfig config = new Gson().fromJson("{\"detection\":{\"anticheat\":false,\"fastMine\":false,\"blink\":false}}", MyahConfig.class);
        config.migrate();
        assertFalse(config.detection.anticheat);
        assertFalse(config.detection.fastMine);
        assertFalse(new Gson().toJson(config.detection).contains("\"blink\""));
        assertTrue(config.detection.aimAssist);
        assertTrue(config.detection.autoClicker);
        assertTrue(config.detection.autoBlock);
        assertTrue(config.detection.legitScaffold);
        assertTrue(config.detection.noFall);
        assertTrue(config.detection.noSlow);
        assertFalse(new Gson().toJson(config.detection).contains("\"nuker\""));
        assertTrue(config.detection.scaffold);
        assertTrue(config.detection.protocol);
        assertEquals(5F, config.detection.flagIntervalSeconds, 0F);
        assertTrue(config.detection.pingSound);
        assertFalse(config.detection.hideChatAlerts);
        assertFalse(config.detection.ignoreBots);
    }

    @Test public void observerPortOptionsPersistAndClampToSourceRanges() {
        Gson gson = new Gson();
        MyahConfig config = new MyahConfig();
        config.detection.flagIntervalSeconds = 0F;
        config.detection.ignoredPlayers = "Friend_1, Friend_2";
        config.detection.pingSound = false;
        config.detection.hideChatAlerts = true;
        config = gson.fromJson(gson.toJson(config), MyahConfig.class);
        config.migrate();
        assertEquals(0F, config.detection.flagIntervalSeconds, 0F);
        assertEquals("Friend_1, Friend_2", config.detection.ignoredPlayers);
        assertFalse(config.detection.pingSound);
        assertTrue(config.detection.hideChatAlerts);
        config.detection.flagIntervalSeconds = Float.NaN;
        config.detection.botDelaySeconds = Float.POSITIVE_INFINITY;
        config.migrate();
        assertEquals(5F, config.detection.flagIntervalSeconds, 0F);
        assertEquals(1F, config.detection.botDelaySeconds, 0F);
        config.detection.flagIntervalSeconds = 100F;
        config.detection.botDelaySeconds = 100F;
        config.migrate();
        assertEquals(60F, config.detection.flagIntervalSeconds, 0F);
        assertEquals(10F, config.detection.botDelaySeconds, 0F);
    }

    @Test public void movesLegacyQuicksandDefaultToBundledInter() {
        MyahConfig config = new MyahConfig();
        config.version = 26;
        config.appearance.font = "Quicksand";
        config.migrate();
        assertEquals("Inter", config.appearance.font);
    }

    @Test public void keepsQuicksandWhenChosenAfterTheInterMigration() {
        MyahConfig config = new MyahConfig();
        config.appearance.font = "quicksand";
        config.migrate();
        assertEquals("Quicksand", config.appearance.font);
        config.appearance.font = "unknown";
        config.migrate();
        assertEquals("Inter", config.appearance.font);
    }

    @Test public void removedClickGuiThemesFallBackToRocket() {
        for (String removed : Arrays.asList("Atmosphere", "Wurst", "Tenacity", "Default", "Meteor", "Astolfo")) {
            MyahConfig config = new MyahConfig();
            config.clickGui.theme = removed;
            config.migrate();
            assertEquals("Rocket", config.clickGui.theme);
            assertFalse(MyahConfig.SUPPORTED_CLICK_GUI_THEMES.contains(removed));
        }
        assertEquals(Arrays.asList("Rocket", "Classic"), MyahConfig.SUPPORTED_CLICK_GUI_THEMES);
    }

    @Test public void keepsAKnownBrandLogoAndReplacesAnUnknownOne() {
        MyahConfig config = new MyahConfig();
        config.clickGui.logo = "neko";
        config.migrate();
        assertEquals("Neko", config.clickGui.logo);
        config.clickGui.logo = "missing";
        config.migrate();
        assertEquals("Default", config.clickGui.logo);
        config.clickGui.logo = null;
        config.migrate();
        assertEquals("Default", config.clickGui.logo);
    }

    @Test public void foldsTheLegacyClassicLayoutIntoTheTheme() {
        MyahConfig config = new Gson().fromJson(
            "{\"version\":27,\"clickGui\":{\"theme\":\"Meteor\",\"layout\":\"Classic\"}}", MyahConfig.class);
        config.migrate();
        assertEquals("Classic", config.clickGui.theme);
        assertNull(config.clickGui.layout);
        config.clickGui.theme = "classic";
        config.migrate();
        assertEquals("Classic", config.clickGui.theme);
    }

    @Test public void legacyRocketLayoutKeepsTheRocketTheme() {
        MyahConfig config = new Gson().fromJson(
            "{\"version\":27,\"clickGui\":{\"theme\":\"Astolfo\",\"layout\":\"Rocket\"}}", MyahConfig.class);
        config.migrate();
        assertEquals("Rocket", config.clickGui.theme);
    }

    @Test public void defaultsAndClampsResourceScaleWhilePreservingSavedPositions() {
        MyahConfig config = new Gson().fromJson("{\"resourceCount\":{\"x\":0.25,\"y\":0.6}}", MyahConfig.class);
        config.migrate();
        assertEquals(1F, config.resourceCount.scale, 0F);
        assertEquals(.25F, config.resourceCount.x, 0F);
        assertEquals(.6F, config.resourceCount.y, 0F);
        config.resourceCount.scale = Float.NaN;
        config.migrate();
        assertEquals(1F, config.resourceCount.scale, 0F);
        config.resourceCount.scale = 100F;
        config.migrate();
        assertEquals(2F, config.resourceCount.scale, 0F);
        config.resourceCount.scale = .01F;
        config.migrate();
        assertEquals(.5F, config.resourceCount.scale, 0F);
    }
    @Test public void ignoresRemovedLocalScriptsSettingsInExistingConfigs() {
        Gson gson = new Gson();
        MyahConfig config = gson.fromJson("{\"scripting\":{\"enabled\":true},\"overlay\":{\"enabled\":false}}", MyahConfig.class);
        config.migrate();
        assertFalse(config.overlay.enabled);
        assertFalse(gson.toJson(config).contains("\"scripting\""));
    }

    @Test public void selfDebugOptionsAreOptIn() {
        MyahConfig config = new MyahConfig();
        assertEquals(false, config.overlay.includeSelf);
        assertEquals(false, config.users.ircEnabled);
        assertTrue(config.clickGui.showArtwork);
    }

    @Test public void enablesViewingOtherUsersForMigratedAccounts() {
        MyahConfig config = new MyahConfig();
        config.version = 20;
        config.users.mode = MyahConfig.USER_MODE_ACCOUNT;
        config.users.username = "myah_user";
        config.users.role = "unexpected";

        config.migrate();

        assertEquals(true, config.users.viewOtherUsers);
        assertEquals("User", config.users.role);
    }

    @Test
    public void migratesAndSanitizesClickGuiState() {
        MyahConfig config = new MyahConfig();
        config.version = 1;
        config.clickGui.centerX = Float.NaN;
        config.clickGui.centerY = 2F;
        config.clickGui.selectedCategory = "  Alerts  ";
        config.clickGui.expandedModules = Arrays.asList(" alerts ", "", null, "alerts", "anticheat-b2", "overlay");

        config.migrate();

        assertEquals(MyahConfig.CURRENT_VERSION, config.version);
        assertEquals(-1F, config.clickGui.centerX, 0F);
        assertEquals(1F, config.clickGui.centerY, 0F);
        assertEquals("Alerts", config.clickGui.selectedCategory);
        assertEquals(Arrays.asList("alerts", "overlay"), config.clickGui.expandedModules);
    }

    @Test public void preservesEncodedMouseClickGuiBindings() {
        MyahConfig config = new MyahConfig();
        config.clickGuiKey = -1;

        config.migrate();

        assertEquals(-1, config.clickGuiKey);
    }

    @Test public void sanitizesOverlayColumnsAndPreservesOrder() {
        MyahConfig config = new MyahConfig();
        config.overlay.columns = Arrays.asList(null, " fkdr ", "IGN", "FKDR", "unknown");

        config.migrate();

        assertEquals(Arrays.asList("FKDR", "IGN"), config.overlay.columns);
    }

    @Test public void normalizesOverlayThemeAndMapsRemovedSelectionsToAtmosphere() {
        MyahConfig config = new MyahConfig();
        assertEquals(MyahConfig.OVERLAY_THEME_ATMOSPHERE, config.overlay.theme);
        assertFalse(MyahConfig.SUPPORTED_OVERLAY_THEMES.contains("OG"));
        assertFalse(MyahConfig.SUPPORTED_OVERLAY_THEMES.contains("Grid"));
        assertFalse(MyahConfig.SUPPORTED_OVERLAY_THEMES.contains("Smooth"));
        assertFalse(MyahConfig.SUPPORTED_OVERLAY_THEMES.contains("myau"));
        config.overlay.theme = " atmosphere ";

        config.migrate();

        assertEquals(MyahConfig.OVERLAY_THEME_ATMOSPHERE, config.overlay.theme);
        config.overlay.theme = "Raven bS";
        config.migrate();
        assertEquals(MyahConfig.OVERLAY_THEME_ATMOSPHERE, config.overlay.theme);
        config.overlay.theme = "Classic";
        config.migrate();
        assertEquals(MyahConfig.OVERLAY_THEME_ATMOSPHERE, config.overlay.theme);
        config.overlay.theme = "OG";
        config.migrate();
        assertEquals(MyahConfig.OVERLAY_THEME_ATMOSPHERE, config.overlay.theme);
        config.overlay.theme = "classic 1";
        config.migrate();
        assertEquals(MyahConfig.OVERLAY_THEME_ATMOSPHERE, config.overlay.theme);
        config.overlay.theme = "grid";
        config.migrate();
        assertEquals(MyahConfig.OVERLAY_THEME_ATMOSPHERE, config.overlay.theme);
        config.overlay.theme = "yuri";
        config.migrate();
        assertEquals(MyahConfig.OVERLAY_THEME_ATMOSPHERE, config.overlay.theme);
        config.overlay.theme = "pulsive";
        config.migrate();
        assertEquals(MyahConfig.OVERLAY_THEME_ATMOSPHERE, config.overlay.theme);
        config.overlay.theme = "mellow";
        config.migrate();
        assertEquals(MyahConfig.OVERLAY_THEME_MELLOW, config.overlay.theme);
        config.overlay.theme = "smooth";
        config.migrate();
        assertEquals(MyahConfig.OVERLAY_THEME_ATMOSPHERE, config.overlay.theme);
        config.overlay.theme = "tenacity";
        config.migrate();
        assertEquals(MyahConfig.OVERLAY_THEME_TENACITY, config.overlay.theme);
        config.overlay.theme = "MYAU";
        config.migrate();
        assertEquals(MyahConfig.OVERLAY_THEME_ATMOSPHERE, config.overlay.theme);
        config.clickGui.theme = "atmosphere";
        config.migrate();
        assertEquals("Rocket", config.clickGui.theme);
        config.clickGui.theme = "Rise";
        config.migrate();
        assertEquals("Rocket", config.clickGui.theme);
        config.overlay.playerDetection = " near ";
        config.migrate();
        assertEquals(MyahConfig.OVERLAY_DETECTION_GEN_DISCOVERY, config.overlay.playerDetection);
        config.overlay.playerDetection = "invalid";
        config.migrate();
        assertEquals(MyahConfig.OVERLAY_DETECTION_WHO, config.overlay.playerDetection);
        config.providers.statsApi = " hypixel ";
        config.migrate();
        assertEquals(MyahConfig.STATS_API_HYPIXEL, config.providers.statsApi);
        config.providers.statsApi = "invalid";
        config.migrate();
        assertEquals(MyahConfig.STATS_API_MYAH, config.providers.statsApi);
        config.providers.statsApi = " aurora ";
        config.migrate();
        assertEquals(MyahConfig.STATS_API_AURORA, config.providers.statsApi);
    }

    @Test public void migratesExistingInstallsToMyahStatsAndCreatesGuestId() {
        MyahConfig config = new MyahConfig();
        config.version = 24;
        config.providers.statsApi = MyahConfig.STATS_API_PRISM;

        config.migrate();

        assertEquals(MyahConfig.STATS_API_MYAH, config.providers.statsApi);
        assertTrue(config.users.guestId.matches("[0-9a-f-]{36}"));
    }

    @Test public void ignoresRemovedClientSpoofStateInLegacyJson() {
        MyahConfig config = JsonFiles.GSON.fromJson("{\"clientSpoof\":{\"brand\":\"lunar\"}}", MyahConfig.class);

        config.migrate();

        assertEquals(MyahConfig.CURRENT_VERSION, config.version);
    }

    @Test public void keepsUrchinEnabledWhenSwitchingStatsApis() {
        MyahConfig config = new MyahConfig();
        config.providers.urchinEnabled = true;
        config.providers.statsApi = MyahConfig.STATS_API_HYPIXEL;

        config.migrate();
        assertEquals(MyahConfig.STATS_API_HYPIXEL, config.providers.statsApi);
        assertEquals(true, config.providers.urchinEnabled);

        config.providers.statsApi = MyahConfig.STATS_API_PRISM;
        config.migrate();
        assertEquals(MyahConfig.STATS_API_PRISM, config.providers.statsApi);
        assertEquals(true, config.providers.urchinEnabled);
    }

    @Test public void clampsLocalFakerSettings() {
        MyahConfig config = new MyahConfig();
        config.fakers.fakeRank = "invalid";
        config.fakers.fakeStars = 9999;
        config.fakers.fakeName = "not a valid name";

        config.migrate();

        assertEquals("MVP+", config.fakers.fakeRank);
        assertEquals(1000, config.fakers.fakeStars);
        assertEquals("Hidden", config.fakers.fakeName);
    }

    @Test public void preservesValidatedCustomRanks() {
        MyahConfig config = new MyahConfig();
        config.fakers.fakeRank = "custom";
        config.fakers.customRank = "MYAH-DEV";

        config.migrate();

        assertEquals(MyahConfig.FAKE_RANK_CUSTOM, config.fakers.fakeRank);
        assertEquals("MYAH-DEV", config.fakers.displayedRank());
        assertTrue(MyahConfig.validCustomRank("Rank+_1"));
        assertFalse(MyahConfig.validCustomRank("rank with spaces"));
    }

    @Test public void migratesLegacyUserServiceEndpointsToTheConfiguredEndpoint() {
        MyahConfig config = new MyahConfig();
        config.version = 22;
        config.users.serviceUrl = "ws://127.0.0.1:8080/v1/socket";

        config.migrate();

        assertEquals(MyahConfig.USER_SERVICE_URL, config.users.serviceUrl);
        config.version = 23;
        config.users.serviceUrl = "wss://206.217.141.184:3712/v1/socket";
        config.migrate();
        assertEquals(MyahConfig.USER_SERVICE_URL, config.users.serviceUrl);
        config.users.serviceMode = "local";
        config.migrate();
        assertEquals(MyahConfig.LOCAL_USER_SERVICE_URL, config.users.serviceUrl);
        assertTrue(!new Gson().toJson(config).contains("serviceUrl"));
    }

    @Test public void clampsNumericSettingsUsedByControls() {
        MyahConfig config = new MyahConfig();
        config.overlay.scale = 5F;
        config.overlay.opacity = -10;
        config.notifications.durationMs = Integer.MAX_VALUE;
        config.providers.statsTtlMs = 1L;

        config.migrate();

        assertEquals(1.5F, config.overlay.scale, 0F);
        assertEquals(90, config.overlay.opacity);
        assertEquals(10000, config.notifications.durationMs);
        assertEquals(30000L, config.providers.statsTtlMs);
    }

    @Test
    public void normalizesMediaDisplayModes() {
        assertEquals(MyahConfig.OVERLAY_THEME_SMOOTH, MyahConfig.normalizedMediaMode(" smooth "));
        assertEquals(MyahConfig.OVERLAY_THEME_ATMOSPHERE, MyahConfig.normalizedMediaMode("Tenacity"));
        assertEquals(MyahConfig.OVERLAY_THEME_ATMOSPHERE, MyahConfig.normalizedMediaMode(null));
    }
}
