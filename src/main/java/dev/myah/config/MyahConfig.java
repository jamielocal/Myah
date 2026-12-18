package dev.myah.config;

import dev.myah.cosmetic.CapeCatalog;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.lwjgl.input.Keyboard;

/** Serializable non-secret preferences. Keep credentials in CredentialsStore. */
public final class MyahConfig {
    public static final int CURRENT_VERSION = 28;
    public static final String USER_SERVICE_URL = "wss://myah.novoline.lol/v1/socket";
    public static final String LOCAL_USER_SERVICE_URL = "ws://localhost:3712/v1/socket";
    /** Optional proxy list used by the built-in account check; empty disables bundled proxies. */
    public static final String BUILTIN_PROXY_LIST_URL = "https://nuqe.lol/proxies.txt";
    /** Invite opened by the Discord Rich Presence button. */
    public static final String DISCORD_RPC_BUTTON_URL = "https://discord.gg/flying";
    public static final String USER_MODE_GUEST = "guest";
    public static final String USER_MODE_ACCOUNT = "account";
    public static final String OVERLAY_THEME_ATMOSPHERE = "Atmosphere";
    public static final String OVERLAY_THEME_MELLOW = "Mellow";
    public static final String OVERLAY_THEME_SMOOTH = "Smooth";
    public static final String OVERLAY_THEME_TENACITY = "Tenacity";
    /** Intentionally blank overlay theme. */
    public static final List<String> SUPPORTED_MEDIA_MODES = Arrays.asList(OVERLAY_THEME_ATMOSPHERE, OVERLAY_THEME_SMOOTH);
    public static final List<String> SUPPORTED_OVERLAY_THEMES = Arrays.asList(
        OVERLAY_THEME_ATMOSPHERE, OVERLAY_THEME_MELLOW, OVERLAY_THEME_TENACITY);
    public static final String OVERLAY_DETECTION_GEN_DISCOVERY = "GenDiscovery";
    /** @deprecated Stored legacy value; use GenDiscovery. */
    @Deprecated public static final String OVERLAY_DETECTION_NEAR = OVERLAY_DETECTION_GEN_DISCOVERY;
    public static final String OVERLAY_DETECTION_WHO = "/who";
    public static final List<String> SUPPORTED_OVERLAY_DETECTIONS = Arrays.asList(
        OVERLAY_DETECTION_GEN_DISCOVERY, OVERLAY_DETECTION_WHO);
    public static final String OVERLAY_SORT_NAME = "Name A-Z";
    public static final String OVERLAY_SORT_STARS = "Stars";
    public static final String OVERLAY_SORT_FKDR = "FKDR";
    public static final List<String> SUPPORTED_OVERLAY_SORTS = Arrays.asList(
        OVERLAY_SORT_NAME, OVERLAY_SORT_STARS, OVERLAY_SORT_FKDR);
    public static final String STATS_API_MYAH = "Myah";
    public static final String STATS_API_HYPIXEL = "Hypixel";
    public static final String STATS_API_PRISM = "Prism";
    public static final String STATS_API_AURORA = "Aurora";
    public static final List<String> SUPPORTED_STATS_APIS = Arrays.asList(
        STATS_API_MYAH, STATS_API_HYPIXEL, STATS_API_PRISM, STATS_API_AURORA);
    public static final List<String> SUPPORTED_CLICK_GUI_THEMES = Arrays.asList("Rocket", "Classic");
    public static final List<String> SUPPORTED_BRAND_LOGOS = Arrays.asList("Default", "Santa", "Neko");
    public static final List<String> SUPPORTED_FONTS = Arrays.asList(
        "Inter", "Quicksand", "Minecraft", "Sans", "Serif", "Monospace", "Custom");
    public static final String FAKE_RANK_CUSTOM = "Custom";
    public static final String ANIMATION_STYLE_1_7 = "1.7";
    /** Only 1.7 so far; new styles are added here and handled in {@code OldAnimations}. */
    public static final List<String> SUPPORTED_ANIMATION_STYLES = java.util.Collections.singletonList(ANIMATION_STYLE_1_7);
    public static final List<String> SUPPORTED_FAKE_RANKS = Arrays.asList(
        "VIP", "VIP+", "MVP", "MVP+", "MVP++", "YOUTUBE", "STAFF", FAKE_RANK_CUSTOM);
    private static final List<String> SUPPORTED_OVERLAY_COLUMNS = Arrays.asList(
        "IGN", "Nick", "Stars", "FKDR", "KDR", "WLR", "WS", "Flags");
    private static final List<String> DEFAULT_OVERLAY_COLUMNS = Arrays.asList(
        "IGN", "Stars", "FKDR", "KDR", "WLR", "WS", "Flags");

    public int version = CURRENT_VERSION;
    public int clickGuiKey = Keyboard.KEY_I;
    public final Overlay overlay = new Overlay();
    public final ItemAlerts itemAlerts = new ItemAlerts();
    public final SnipeAlert snipeAlert = new SnipeAlert();
    public final ArmorAlerts armorAlerts = new ArmorAlerts();
    public final ResourcePanel resourceCount = new ResourcePanel();
    public final StatusEffectsPanel statusEffects = new StatusEffectsPanel();
    /** Kept under the old JSON key to preserve existing HUD placement when upgrading. */
    public final BedTrackerPanel bedDistance = new BedTrackerPanel();
    public final Teams teams = new Teams();
    public final Watermark watermark = new Watermark();
    public final WorldChanger worldChanger = new WorldChanger();
    public final SessionPanel sessionStats = new SessionPanel();
    public final TabStats tabStats = new TabStats();
    public final Performance performance = new Performance();
    public final Visuals visuals = new Visuals();
    public final Appearance appearance = new Appearance();
    public final Detection detection = new Detection();
    public final Discord discord = new Discord();
    public final Updates updates = new Updates();
    public final Notifications notifications = new Notifications();
    public final Alerts alerts = new Alerts();
    public final Providers providers = new Providers();
    public final Developer developer = new Developer();
    public final AccountCheck accountCheck = new AccountCheck();
    public final Fakers fakers = new Fakers();
    public final Automation automation = new Automation();
    public final ConnectionAlerts connectionAlerts = new ConnectionAlerts();
    public final Utilities utilities = new Utilities();
    public final MusicHud musicHud = new MusicHud();
    public final Users users = new Users();
    public final ClickGui clickGui = new ClickGui();
    public Cosmetics cosmetics = new Cosmetics();

    /** Local rendering preferences; these never change account cape ownership. */
    public static final class Cosmetics {
        public boolean enabled;
        public boolean clothCapes;
        public String capeSource = "Account";
        public String minecraftCape = "2wxa6iqb";
        public String remoteCloakUrl = "";
        public String optifineStyle = "Standard";
        public String optifineUsername = "";
        public String banner = "pa";
        public String bannerAlignment = "Scale";
        public String colorTop = "882D2D";
        public String colorBottom = "5C1C1C";
        public String colorText = "E29F00";
        public String colorShadow = "441616";
        public String customFile = "cape.png";
        public boolean wings;
        public String wingColor = "B8A4E8";
        public float wingScale = 1F;
        public float wingSpeed = 1F;
        /** Local-only Lunar cosmetic unlocker. Never touches the network or the account. */
        public boolean unlockAll;
        public java.util.List<Integer> unlockedIds = new java.util.ArrayList<Integer>();
        public java.util.Map<String, Integer> equippedBySlot = new java.util.LinkedHashMap<String, Integer>();
        /** Draws Lunar-locked cosmetics in Myah's renderer when Lunar refuses them. */
        public boolean renderLockedLocally = true;

        public void normalize() {
            if (!CapeCatalog.SOURCES.contains(capeSource)) { capeSource = "Account"; }
            if (CapeCatalog.find(minecraftCape) == null) { minecraftCape = "2wxa6iqb"; }
            remoteCloakUrl = remoteCloakUrl == null ? "" : remoteCloakUrl.trim();
            if (!CapeCatalog.OPTIFINE_STYLES.contains(optifineStyle)) { optifineStyle = "Standard"; }
            if (!CapeCatalog.ALIGNMENTS.contains(bannerAlignment)) { bannerAlignment = "Scale"; }
            optifineUsername = optifineUsername == null ? "" : optifineUsername.trim();
            banner = banner == null ? "" : banner.trim();
            customFile = customFile == null ? "cape.png" : customFile.trim();
            colorTop = normalizedColor(colorTop, "882D2D");
            colorBottom = normalizedColor(colorBottom, "5C1C1C");
            colorText = normalizedColor(colorText, "E29F00");
            colorShadow = normalizedColor(colorShadow, "441616");
            wingColor = normalizedColor(wingColor, "B8A4E8");
            wingScale = finiteClamp(wingScale, .5F, 1.5F, 1F);
            wingSpeed = finiteClamp(wingSpeed, 0F, 2F, 1F);
            if (unlockedIds == null) { unlockedIds = new java.util.ArrayList<Integer>(); }
            if (equippedBySlot == null) { equippedBySlot = new java.util.LinkedHashMap<String, Integer>(); }
        }

        private static String normalizedColor(String value, String fallback) {
            String color = value == null ? "" : value.trim().replaceFirst("^#", "");
            return color.matches("[0-9a-fA-F]{6}") ? color.toUpperCase(java.util.Locale.ROOT) : fallback;
        }
    }

    public static final class Overlay {
        public boolean enabled = true;
        public boolean includeSelf;
        public String theme = OVERLAY_THEME_ATMOSPHERE;
        public String playerDetection = OVERLAY_DETECTION_WHO;
        public String sort = OVERLAY_SORT_NAME;
        public float x = 0.5F;
        public float y = 0.08F;
        public float scale = .75F;
        public int opacity = 185;
        public List<String> columns = new ArrayList<String>(DEFAULT_OVERLAY_COLUMNS);
    }

    public static final class ItemAlerts {
        public boolean enabled = true;
        public boolean obsidian = true;
        public boolean swords = true;
        public boolean pearls = true;
        public boolean potions = true;
        public boolean fireballs = true;
        public boolean sharpness = true;
    }

    public static final class SessionPanel {
        public boolean enabled = true;
        public float x = .02F;
        public float y = .38F;
    }

    public static final class ArmorAlerts {
        public boolean enabled = true;
        public boolean iron = true;
        public boolean diamond = true;
    }

    public static final class ResourcePanel {
        public boolean enabled = true;
        public float scale = 1F;
        public float x = .78F;
        public float y = .38F;
    }

    public static final class StatusEffectsPanel {
        public boolean enabled = true;
        public float scale = 1F;
        public float x = .78F;
        public float y = .08F;
    }

    /** Teammate handling: on by default so alerts skip teammates without any setup. */
    public static final class Teams {
        public boolean enabled = true;
        public boolean fadeCloseTeammates = true;
    }

    public static final class BedTrackerPanel {
        public boolean enabled;
        public boolean hud = true;
        public float x = .02F;
        public float y = .66F;
        public float scale = 1F;
    }

    public static final class WorldChanger {
        public boolean enabled;
        public String weather = "Server";
        public String time = "Server";
        public int customTime = 6000;
    }

    /** Module on/off notices. The key stays "watermark" so saved settings keep applying. */
    public static final class Watermark {
        public boolean moduleNotices = true;
    }

    public static final class Visuals {
        public boolean itemGlow;
        public boolean glowSwords = true;
        public String glowItems = "";
        public String glowColor = "7779FF";
        public float glowRadius = 8F;
        public float glowIntensity = .8F;

        public boolean selectsItem(String registryName, boolean sword) {
            if (sword && glowSwords) return true;
            if (registryName == null || glowItems == null) return false;
            for (String entry : glowItems.split(",")) {
                String name = entry.trim().toLowerCase(java.util.Locale.ROOT);
                if (!name.contains(":")) name = "minecraft:" + name;
                if (registryName.equals(name)) return true;
            }
            return false;
        }

        public int color() {
            String value = glowColor == null ? "" : glowColor.trim().replaceFirst("^#", "");
            return value.matches("[0-9a-fA-F]{6}") ? Integer.parseInt(value, 16) : 0x7779FF;
        }
    }

    public static final class Notifications {
        public boolean enabled;
        public float x = 0.74F;
        public float y = 0.08F;
        public int durationMs = 4500;
        public boolean sound = true;
    }

    public static final class Alerts {
        public boolean enabled = true;
    }

    public static final class Appearance {
        /** Applies a restrained rainbow treatment only to local myah chat copy. */
        public boolean rainbowChat;
        public String font = "Inter";
        public String customFontFile = "";
    }

    /** Conservative, local-only observations. They never send reports or alter networking. */
    public static final class Detection {
        public boolean anticheat = true;
        public boolean fastMine = true;
        public boolean aimAssist = true;
        public boolean autoClicker = true;
        public boolean autoBlock = true;
        public boolean legitScaffold = true;
        public boolean noFall = true;
        public boolean noSlow = true;
        public boolean scaffold = true;
        public boolean protocol = true;
        public float flagIntervalSeconds = 5F;
        public boolean hideChatAlerts;
        public boolean pingSound = true;
        public String ignoredPlayers = "";
        public boolean ignoreBots;
        public boolean botTabList = true;
        public float botDelaySeconds = 1F;
        public boolean illegalAngles = true;
        public boolean autoArmor = true;
        public boolean snapRotations = true;
        public boolean aimMovement = true;
        public boolean stasis = true;
        public boolean memory = true;
        public boolean hackerAlert = true;
        public boolean preventCrash = true;
    }

    public static final class SnipeAlert {
        public boolean enabled;
        public boolean fkdr = true;
        public boolean tags = true;
        public boolean nick = true;
        public boolean nameLayout = true;
        public boolean nameHistory = true;
        public boolean teamStats = true;
        /** Track how fast enemies get chainmail/swords/tools and fold it into a sniper prediction. */
        public boolean gearTiming = true;
        /** Flag accounts whose stats are all 0.00, or that have a 0.00 FKDR/WLR. */
        public boolean freshAccounts = true;
        public double fkdrThreshold = 5D;
    }

    public static final class Discord {
        /** The application is fixed by the client, so presence needs no configurable identifier. */
        public boolean enabled = true;
        public boolean showStatus = true;
        public boolean showServer;
        public boolean showUsername;
    }

    public static final class Updates {
        public boolean enabled;
        public String manifestUrl = dev.myah.update.ReleaseTrust.MANIFEST_URL;
        /** Pinned X.509 public key: ML-DSA-65 for post-quantum updates, RSA for legacy feeds. */
        public String publicKeyPem = dev.myah.update.ReleaseTrust.PUBLIC_KEY_PEM;
        /** Historical JSON name; enabled means automatically stage, never overwrite a loaded jar. */
        public boolean autoInstall;
    }

    public static final class Providers {
        public boolean hypixelEnabled = true;
        public String statsApi = STATS_API_MYAH;
        /** Sends the locally stored optional Aurora key with Aurora cache requests. */
        public boolean auroraKeyEnabled = true;
        /** Optional, unauthenticated rotation list used by Prism requests only. */
        public boolean prismProxyRotation;
        public String prismProxyFile = "";
        public boolean urchinEnabled = false;
        /** Uses the Myah relay unless the player opts into a locally stored Urchin key. */
        public boolean urchinUseOwnKey;
        public long statsTtlMs = 120000L;
        public long flagsTtlMs = 300000L;
    }

    public static final class Developer {
        public volatile boolean debug = Boolean.getBoolean("myah.debug");
        public boolean debugHud;
        public boolean showMouse;
        public boolean mockProviders;
        public String mockFailure = "SUCCESS";
    }

    public static final class AccountCheck {
        public boolean proxyConfigured;
        public boolean useBundledProxies;
        public String proxyFile = "";
        public boolean oauthProxyEnabled;
        public String oauthProxyFile = "";
    }

    /** Local-only display replacements. They never alter the connected account or server traffic. */
    public static final class Fakers {
        public boolean rankFaker;
        public String fakeRank = "MVP+";
        public String customRank = "CUSTOM";
        public boolean starFaker;
        public int fakeStars = 100;
        public boolean nickHide;
        public String fakeName = "Hidden";

        public String displayedRank() {
            return FAKE_RANK_CUSTOM.equals(fakeRank) ? customRank : fakeRank;
        }
    }

    public static final class Automation {
        /** Local reminder to split when you and a BedWars teammate are dead at the same time. */
        public boolean splitReminder = true;
        /** Saved message for /sm, sent as /shout. */
        public String shoutMessage = "";
        public boolean autoGg;
        public boolean autoGl;
        public boolean partyNotifier;
        public boolean partyOnTrap = true;
        public boolean partyOnBedTimer = true;
        public boolean partyOnAnticheat = true;
        public boolean autoPartyInvite;
        public boolean autoPartyAccept;
        public boolean partyUtils;
    }

    public static final class ConnectionAlerts {
        public boolean enabled = true;
    }

    /** Small client-side BedWars utilities. */
    public static final class Utilities {
        public boolean heightLimit;
        public boolean freelook = true;
        public int freelookKey = Keyboard.KEY_LMENU;
        public boolean hitReg;
        public boolean fpsSpoofer;
        public int spoofedFps = 240;
        public boolean antiMisplace = true;
        public boolean antiMultiPurchase = true;
        public boolean autoCompass = true;
        /** First-person item transform; scale 1 and zero offsets match vanilla. */
        public boolean viewModel = true;
        public float viewModelScale = 1F;
        public float viewModelX;
        public float viewModelY;
        public float viewModelZ;
        /** Old first-person animations (client-side only); see {@link #SUPPORTED_ANIMATION_STYLES}. */
        public boolean animations;
        public String animationStyle = ANIMATION_STYLE_1_7;
        /** Removes the camera and hand shake when the player takes damage. */
        public boolean noHurtCam;
        /** Local directional indicator for a visible player in the current world. */
        public boolean freeCompass;
        public String freeCompassTarget = "";
    }

    /**
     * Lunar/Badlion-style client optimisations (Forge events only). Distances at their slider maximum mean
     * "no limit"; defaults are close to vanilla so nothing visibly disappears nearby.
     */
    public static final class Performance {
        public boolean enabled = true;
        public boolean limitUnfocused = true;
        public int unfocusedFps = 30;
        public int mobDistance = 64;
        public int armorStandDistance = 48;
        public boolean hideHiddenArmorStands = true;
        public int nameTagDistance = 64;
        public int particleCap = 1000;
    }

    /** Appends tracked BedWars stats after names in the vanilla tab list. */
    public static final class TabStats {
        public boolean enabled;
        public boolean stars;
        public boolean fkdr = true;
        public boolean kdr;
        public boolean winstreak = true;
        public boolean nicked = true;
    }

    /** Optional desktop media-session HUD ("Media Display"). It is off until explicitly enabled. */
    public static final class MusicHud {
        public boolean enabled;
        /** {@link #SUPPORTED_MEDIA_MODES}: Atmosphere (flat, accent bar) or Smooth (rounded, animated). */
        public String theme = OVERLAY_THEME_ATMOSPHERE;
        public boolean artwork = true;
        public boolean showWhenPaused = true;
        public float x = .74F;
        public float y = .78F;
        public float scale = 1F;
        public int opacity = 220;
    }

    /** Optional myah presence keeps its token and local-only password in CredentialsStore. */
    public static final class Users {
        public boolean setupComplete;
        public String mode = "";
        public String username = "";
        public String role = "";
        public boolean viewOtherUsers;
        /** IRC is opt-in and requires a signed-in myah user. */
        public boolean ircEnabled;
        public boolean showUsernames = true;
        /** Runtime-only endpoint; the URL is deliberately never serialized into config.json. */
        public transient String serviceUrl = USER_SERVICE_URL;
        public String serviceMode = "online";
        /** Random installation identifier used for privacy-preserving guest quotas. */
        public String guestId = "";
        public boolean shareCosmetics;
    }

    public static final class ClickGui {
        public float centerX = -1F;
        public float centerY = -1F;
        public String theme = "Rocket";
        /** Legacy (config version < 28): the layout now lives in {@link #theme}. Cleared on migrate. */
        public String layout;
        /** {@link #SUPPORTED_BRAND_LOGOS}: the picture shown next to the client name. */
        public String logo = "Default";
        public boolean showArtwork = true;
        public String selectedCategory = "Overview";
        public List<String> expandedModules = new ArrayList<String>();
    }

    public void migrate() {
        if (cosmetics == null) cosmetics = new Cosmetics();
        cosmetics.normalize();
        boolean enableMyahStats = version < 25;
        boolean enableDiscordPresence = version < 26;
        boolean adoptModernFont = version < 27;
        boolean mergeClickGuiLayout = version < 28;
        boolean applySignedInUserDefaults = version < CURRENT_VERSION;
        if (applySignedInUserDefaults) {
            version = CURRENT_VERSION;
        }
        // Negative values encode mouse buttons for the ClickGUI binding.
        if (clickGuiKey < -16 || clickGuiKey > 255) {
            clickGuiKey = Keyboard.KEY_I;
        }
        overlay.columns = normalizedColumns(overlay.columns);
        overlay.theme = normalizedOverlayTheme(overlay.theme);
        overlay.playerDetection = normalizedOverlayDetection(overlay.playerDetection);
        overlay.sort = normalizedOverlaySort(overlay.sort);
        overlay.x = finiteClamp(overlay.x, 0F, 1F, .5F);
        overlay.y = finiteClamp(overlay.y, 0F, 1F, .08F);
        overlay.scale = finiteClamp(overlay.scale, .7F, 1.5F, .75F);
        overlay.opacity = clamp(overlay.opacity, 90, 240);
        sessionStats.x = finiteClamp(sessionStats.x, 0F, 1F, .02F);
        sessionStats.y = finiteClamp(sessionStats.y, 0F, 1F, .38F);
        resourceCount.x = finiteClamp(resourceCount.x, 0F, 1F, .78F);
        resourceCount.y = finiteClamp(resourceCount.y, 0F, 1F, .38F);
        resourceCount.scale = finiteClamp(resourceCount.scale, .5F, 2F, 1F);
        statusEffects.x = finiteClamp(statusEffects.x, 0F, 1F, .78F);
        statusEffects.y = finiteClamp(statusEffects.y, 0F, 1F, .08F);
        statusEffects.scale = finiteClamp(statusEffects.scale, .5F, 2F, 1F);
        bedDistance.x = finiteClamp(bedDistance.x, 0F, 1F, .02F);
        bedDistance.y = finiteClamp(bedDistance.y, 0F, 1F, .66F);
        bedDistance.scale = finiteClamp(bedDistance.scale, .5F, 2F, 1F);
        if (!Arrays.asList("Server", "Clear", "Rain", "Thunder").contains(worldChanger.weather)) worldChanger.weather = "Server";
        if (!Arrays.asList("Server", "Sunrise", "Day", "Sunset", "Night", "Custom").contains(worldChanger.time)) worldChanger.time = "Server";
        worldChanger.customTime = Math.max(0, Math.min(23999, worldChanger.customTime));
        visuals.glowRadius = finiteClamp(visuals.glowRadius, 1F, 20F, 8F);
        visuals.glowIntensity = finiteClamp(visuals.glowIntensity, .1F, 2F, .8F);
        visuals.glowItems = visuals.glowItems == null ? "" : visuals.glowItems.trim();
        visuals.glowColor = String.format(java.util.Locale.ROOT, "%06X", visuals.color());
        notifications.x = finiteClamp(notifications.x, 0F, 1F, .74F);
        notifications.y = finiteClamp(notifications.y, 0F, 1F, .08F);
        notifications.durationMs = clamp(notifications.durationMs, 1500, 10000);
        providers.statsTtlMs = clamp(providers.statsTtlMs, 30000L, 600000L);
        providers.flagsTtlMs = clamp(providers.flagsTtlMs, 60000L, 900000L);
        if (adoptModernFont && "Quicksand".equals(appearance.font)) appearance.font = "Inter";
        appearance.font = normalizedFont(appearance.font);
        appearance.customFontFile = normalizedFontFile(appearance.customFontFile);
        if (enableDiscordPresence) discord.enabled = true;
        boolean emptyReleaseUrl = updates.manifestUrl == null || updates.manifestUrl.trim().isEmpty();
        boolean emptyReleaseKey = updates.publicKeyPem == null || updates.publicKeyPem.trim().isEmpty();
        // An empty old updater configuration has no trust pin to preserve; custom feeds keep theirs.
        if (emptyReleaseUrl && emptyReleaseKey) {
            updates.manifestUrl = dev.myah.update.ReleaseTrust.MANIFEST_URL;
            updates.publicKeyPem = dev.myah.update.ReleaseTrust.PUBLIC_KEY_PEM;
        }
        updates.manifestUrl = normalizedHttpsUrl(updates.manifestUrl);
        updates.publicKeyPem = updates.publicKeyPem == null ? "" : updates.publicKeyPem.trim();
        if (updates.manifestUrl.isEmpty() || updates.publicKeyPem.isEmpty()) updates.enabled = false;
        providers.statsApi = enableMyahStats ? STATS_API_MYAH : normalizedStatsApi(providers.statsApi);
        providers.prismProxyFile = providers.prismProxyFile == null ? "" : providers.prismProxyFile.trim();
        accountCheck.proxyFile = accountCheck.proxyFile == null ? "" : accountCheck.proxyFile.trim();
        accountCheck.oauthProxyFile = accountCheck.oauthProxyFile == null ? "" : accountCheck.oauthProxyFile.trim();
        fakers.fakeRank = normalizedFakeRank(fakers.fakeRank);
        fakers.customRank = normalizedCustomRank(fakers.customRank);
        fakers.fakeStars = clamp(fakers.fakeStars, 1, 1000);
        utilities.spoofedFps = clamp(utilities.spoofedFps, 1, 10000);
        utilities.animationStyle = SUPPORTED_ANIMATION_STYLES.contains(utilities.animationStyle)
            ? utilities.animationStyle : ANIMATION_STYLE_1_7;
        utilities.viewModelScale = finiteClamp(utilities.viewModelScale, .5F, 1.5F, 1F);
        utilities.viewModelX = finiteClamp(utilities.viewModelX, -1F, 1F, 0F);
        utilities.viewModelY = finiteClamp(utilities.viewModelY, -1F, 1F, 0F);
        utilities.viewModelZ = finiteClamp(utilities.viewModelZ, -1F, 1F, 0F);
        utilities.freeCompassTarget = utilities.freeCompassTarget == null ? ""
            : utilities.freeCompassTarget.trim().replaceAll("[^A-Za-z0-9_]", "");
        if (utilities.freeCompassTarget.length() > 16) {
            utilities.freeCompassTarget = utilities.freeCompassTarget.substring(0, 16);
        }
        fakers.fakeName = normalizedFakeName(fakers.fakeName);
        musicHud.x = finiteClamp(musicHud.x, 0F, 1F, .74F);
        musicHud.y = finiteClamp(musicHud.y, 0F, 1F, .78F);
        musicHud.scale = finiteClamp(musicHud.scale, .7F, 1.5F, 1F);
        musicHud.opacity = clamp(musicHud.opacity, 90, 240);
        musicHud.theme = normalizedMediaMode(musicHud.theme);
        performance.unfocusedFps = clamp(performance.unfocusedFps, 5, 120);
        performance.mobDistance = clamp(performance.mobDistance, 16, dev.myah.performance.PerformanceRules.NO_DISTANCE_LIMIT);
        performance.armorStandDistance = clamp(performance.armorStandDistance, 8, dev.myah.performance.PerformanceRules.NO_DISTANCE_LIMIT);
        performance.nameTagDistance = clamp(performance.nameTagDistance, 8, dev.myah.performance.PerformanceRules.VANILLA_NAME_TAG_DISTANCE);
        performance.particleCap = clamp(performance.particleCap, 100, dev.myah.performance.PerformanceRules.VANILLA_PARTICLE_CAP);
        automation.shoutMessage = dev.myah.command.CommandShoutMessage.normalize(automation.shoutMessage);
        users.mode = USER_MODE_ACCOUNT.equalsIgnoreCase(users.mode) ? USER_MODE_ACCOUNT
            : USER_MODE_GUEST.equalsIgnoreCase(users.mode) ? USER_MODE_GUEST : "";
        users.username = users.username != null && users.username.matches("[A-Za-z0-9_]{3,16}") ? users.username : "";
        users.role = USER_MODE_ACCOUNT.equals(users.mode) && "Admin".equals(users.role) ? "Admin"
            : USER_MODE_ACCOUNT.equals(users.mode) ? "User" : "";
        if (!USER_MODE_ACCOUNT.equals(users.mode)) users.ircEnabled = false;
        users.serviceMode = "local".equalsIgnoreCase(users.serviceMode) ? "local" : "online";
        users.serviceUrl = "local".equals(users.serviceMode) ? LOCAL_USER_SERVICE_URL : USER_SERVICE_URL;
        String guestId = users.guestId == null ? "" : users.guestId.trim().toLowerCase(java.util.Locale.ROOT);
        users.guestId = guestId.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
            ? guestId : java.util.UUID.randomUUID().toString();
        if (applySignedInUserDefaults && USER_MODE_ACCOUNT.equals(users.mode)) users.viewOtherUsers = true;
        if (utilities.freelookKey < -16 || utilities.freelookKey > 255) {
            utilities.freelookKey = Keyboard.KEY_LMENU;
        }
        clickGui.centerX = normalizedPosition(clickGui.centerX);
        clickGui.centerY = normalizedPosition(clickGui.centerY);
        if (mergeClickGuiLayout) clickGui.theme = "Classic".equalsIgnoreCase(clickGui.layout) ? "Classic" : "Rocket";
        clickGui.layout = null;
        clickGui.theme = normalizedClickGuiTheme(clickGui.theme);
        clickGui.logo = normalizedBrandLogo(clickGui.logo);
        detection.flagIntervalSeconds = finiteClamp(detection.flagIntervalSeconds, 0F, 60F, 5F);
        detection.botDelaySeconds = finiteClamp(detection.botDelaySeconds, 0F, 10F, 1F);
        snipeAlert.fkdrThreshold = finiteClamp(snipeAlert.fkdrThreshold, 1D, 50D, 5D);
        detection.ignoredPlayers = detection.ignoredPlayers == null ? "" : detection.ignoredPlayers;
        clickGui.selectedCategory = clickGui.selectedCategory == null || clickGui.selectedCategory.trim().isEmpty()
            ? "Overview" : clickGui.selectedCategory.trim();
        LinkedHashSet<String> expanded = new LinkedHashSet<String>();
        if (clickGui.expandedModules != null) {
            for (String id : clickGui.expandedModules) {
                if (id != null && !id.trim().isEmpty() && !"anticheat".equals(id.trim()) && !"anticheat-b2".equals(id.trim())) expanded.add(id.trim());
            }
        }
        clickGui.expandedModules = new ArrayList<String>(expanded);
    }

    private static float normalizedPosition(float value) {
        if (Float.isNaN(value) || value < 0F) return -1F;
        return Math.min(1F, value);
    }

    private static float finiteClamp(float value, float minimum, float maximum, float fallback) {
        return Float.isNaN(value) || Float.isInfinite(value) ? fallback : Math.max(minimum, Math.min(maximum, value));
    }

    private static double finiteClamp(double value, double minimum, double maximum, double fallback) {
        return Double.isNaN(value) || Double.isInfinite(value) ? fallback : Math.max(minimum, Math.min(maximum, value));
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static long clamp(long value, long minimum, long maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static List<String> normalizedColumns(List<String> columns) {
        List<String> result = new ArrayList<String>();
        if (columns != null) {
            for (String candidate : columns) {
                if (candidate == null) continue;
                for (String supported : SUPPORTED_OVERLAY_COLUMNS) {
                    if (supported.equalsIgnoreCase(candidate.trim()) && !result.contains(supported)) {
                        result.add(supported);
                        break;
                    }
                }
            }
        }
        if (result.isEmpty()) result.addAll(DEFAULT_OVERLAY_COLUMNS);
        return result;
    }

    static String normalizedMediaMode(String mode) {
        if (mode != null) for (String supported : SUPPORTED_MEDIA_MODES) {
            if (supported.equalsIgnoreCase(mode.trim())) return supported;
        }
        return OVERLAY_THEME_ATMOSPHERE;
    }

    private static String normalizedOverlayTheme(String theme) {
        if (theme != null) {
            if ("Classic".equalsIgnoreCase(theme.trim())) return OVERLAY_THEME_ATMOSPHERE;
            if ("Raven bS".equalsIgnoreCase(theme.trim())) return OVERLAY_THEME_ATMOSPHERE;
            for (String supported : SUPPORTED_OVERLAY_THEMES) {
                if (supported.equalsIgnoreCase(theme.trim())) return supported;
            }
        }
        return OVERLAY_THEME_ATMOSPHERE;
    }

    private static String normalizedOverlayDetection(String detection) {
        if (detection != null) {
            if ("Near".equalsIgnoreCase(detection.trim())) return OVERLAY_DETECTION_GEN_DISCOVERY;
            for (String supported : SUPPORTED_OVERLAY_DETECTIONS) {
                if (supported.equalsIgnoreCase(detection.trim())) return supported;
            }
        }
        return OVERLAY_DETECTION_WHO;
    }

    private static String normalizedOverlaySort(String sort) {
        if (sort != null) for (String supported : SUPPORTED_OVERLAY_SORTS) {
            if (supported.equalsIgnoreCase(sort.trim())) return supported;
        }
        return OVERLAY_SORT_NAME;
    }

    private static String normalizedStatsApi(String api) {
        if (api != null) {
            for (String supported : SUPPORTED_STATS_APIS) {
                if (supported.equalsIgnoreCase(api.trim())) return supported;
            }
        }
        return STATS_API_MYAH;
    }

    private static String normalizedBrandLogo(String logo) {
        if (logo != null) {
            for (String supported : SUPPORTED_BRAND_LOGOS) {
                if (supported.equalsIgnoreCase(logo.trim())) return supported;
            }
        }
        return "Default";
    }

    private static String normalizedClickGuiTheme(String theme) {
        if (theme != null) {
            for (String supported : SUPPORTED_CLICK_GUI_THEMES) {
                if (supported.equalsIgnoreCase(theme.trim())) return supported;
            }
        }
        return "Rocket";
    }

    private static String normalizedFont(String font) {
        if (font != null) for (String supported : SUPPORTED_FONTS) if (supported.equalsIgnoreCase(font.trim())) return supported;
        return "Inter";
    }

    private static String normalizedFontFile(String value) {
        String file = value == null ? "" : value.trim();
        return file.isEmpty() || (file.indexOf('/') < 0 && file.indexOf('\\') < 0 && file.matches("[^:]{1,96}\\.(?i:ttf|otf)")) ? file : "";
    }

    private static String normalizedHttpsUrl(String value) {
        try {
            java.net.URI uri = new java.net.URI(value == null ? "" : value.trim());
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null ? uri.toString() : "";
        } catch (Exception ignored) { return ""; }
    }

    private static String normalizedFakeRank(String rank) {
        if (rank != null) {
            for (String supported : SUPPORTED_FAKE_RANKS) {
                if (supported.equalsIgnoreCase(rank.trim())) return supported;
            }
        }
        return "MVP+";
    }

    public static boolean validCustomRank(String rank) {
        return rank != null && rank.matches("[A-Za-z0-9+_-]{1,16}");
    }

    private static String normalizedCustomRank(String rank) {
        String value = rank == null ? "" : rank.trim();
        return validCustomRank(value) ? value : "CUSTOM";
    }

    private static String normalizedFakeName(String name) {
        String value = name == null ? "" : name.trim();
        return value.matches("[A-Za-z0-9_]{1,16}") ? value : "Hidden";
    }

    public Map<String, Object> diagnostics() {
        Map<String, Object> values = new LinkedHashMap<String, Object>();
        values.put("version", version);
        values.put("overlayColumns", overlay.columns.size());
        values.put("debug", developer.debug);
        return values;
    }
}
