package dev.myah.ui.clickgui;

import dev.myah.api.mock.MockFailure;
import dev.myah.config.MyahConfig;
import dev.myah.core.MyahCore;
import dev.myah.render.font.FontManager;
import dev.myah.ui.clickgui.component.ModuleComponent;
import dev.myah.ui.clickgui.component.setting.ActionSettingComponent;
import dev.myah.ui.clickgui.component.setting.BooleanSettingComponent;
import dev.myah.ui.clickgui.component.setting.KeybindSettingComponent;
import dev.myah.ui.clickgui.component.setting.ModeSettingComponent;
import dev.myah.ui.clickgui.component.setting.MultiSelectSettingComponent;
import dev.myah.ui.clickgui.component.setting.NumberSettingComponent;
import dev.myah.ui.clickgui.component.setting.TextSettingComponent;
import dev.myah.ui.screen.ApiSetupScreen;
import dev.myah.ui.screen.ComponentPlaygroundScreen;
import dev.myah.ui.screen.CosmeticsScreen;
import dev.myah.ui.screen.FriendsScreen;
import dev.myah.ui.screen.HudEditorScreen;
import dev.myah.ui.screen.UserSetupScreen;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

/** One cached UI view over the existing config and services; it owns no duplicate settings state. */
public final class ClickGuiCatalog {
    // Temporary menu visibility gate for the newly added player checks.
    private static final boolean SHOW_NEW_ANTICHEAT_CHECKS = false;
    private static final List<String> OVERLAY_COLUMNS = Arrays.asList(
        "IGN", "Nick", "Stars", "FKDR", "KDR", "WLR", "WS", "Flags");
    private final MyahCore core;
    private final MyahConfig config;
    private final FontManager fonts;
    private final GuiScreen parent;

    private ClickGuiCatalog(GuiScreen parent) {
        this.core = MyahCore.get();
        this.config = core.config().get();
        this.fonts = core.fonts();
        this.parent = parent;
    }

    public static List<ModuleComponent> create(GuiScreen parent) {
        return new ClickGuiCatalog(parent).create();
    }

    private List<ModuleComponent> create() {
        List<ModuleComponent> modules = new ArrayList<ModuleComponent>();

        ModuleComponent overlay = module("stats-overlay", ClickGuiCategory.GAME, "Stats Overlay",
            "Compact BedWars statistics for visible players",
            new BooleanSupplier() { @Override public boolean getAsBoolean() { return config.overlay.enabled; } },
            new Consumer<Boolean>() { @Override public void accept(Boolean value) { config.overlay.enabled = value; save(); } });
        overlay.add(new ModeSettingComponent(fonts, "Theme", MyahConfig.SUPPORTED_OVERLAY_THEMES,
            () -> config.overlay.theme, value -> { config.overlay.theme = value; save(); }));
        overlay.add(new ModeSettingComponent(fonts, "Player detection", MyahConfig.SUPPORTED_OVERLAY_DETECTIONS,
            () -> config.overlay.playerDetection, value -> { config.overlay.playerDetection = value; save(); }));
        overlay.add(new ModeSettingComponent(fonts, "Sort players", MyahConfig.SUPPORTED_OVERLAY_SORTS,
            () -> config.overlay.sort, value -> { config.overlay.sort = value; save(); }));
        overlay.add(new BooleanSettingComponent(fonts, "Show yourself",
            () -> config.overlay.includeSelf, value -> { config.overlay.includeSelf = value; save(); }));
        overlay.add(new NumberSettingComponent(fonts, "Scale", .7D, 1.5D, .05D, "x",
            () -> config.overlay.scale, value -> { config.overlay.scale = (float) value; save(); }));
        overlay.add(new NumberSettingComponent(fonts, "Surface opacity", 90D, 240D, 5D, "",
            () -> config.overlay.opacity, value -> { config.overlay.opacity = (int) Math.round(value); save(); }));
        overlay.add(new MultiSelectSettingComponent(fonts, "Visible columns", OVERLAY_COLUMNS,
            config.overlay.columns, this::save));
        overlay.add(new ActionSettingComponent(fonts, "Overlay position", "Edit HUD",
            () -> Minecraft.getMinecraft().displayGuiScreen(new HudEditorScreen(parent))));
        modules.add(overlay);

        ModuleComponent alerts = module("trap-alerts", ClickGuiCategory.GAME, "Trap Alerts",
            "Emits a local event when BedWars trap chat is detected",
            () -> config.alerts.enabled, value -> { config.alerts.enabled = value; save(); });
        alerts.add(new ActionSettingComponent(fonts, "Trap event", "Test", () -> core.traps().test()));
        modules.add(alerts);

        ModuleComponent anticheat = module("anticheat", ClickGuiCategory.GAME, "AntiCheat",
            "Local observer checks, aim patterns, movement, and mining advisories", () -> config.detection.anticheat,
            value -> { config.detection.anticheat = value; save(); });
        anticheat.add(new BooleanSettingComponent(fonts, "AimAssist", () -> config.detection.aimAssist,
            value -> { config.detection.aimAssist = value; save(); }));
        anticheat.add(new BooleanSettingComponent(fonts, "AutoClicker", () -> config.detection.autoClicker,
            value -> { config.detection.autoClicker = value; save(); }));
        anticheat.add(new BooleanSettingComponent(fonts, "AutoBlock", () -> config.detection.autoBlock,
            value -> { config.detection.autoBlock = value; save(); }));
        anticheat.add(new BooleanSettingComponent(fonts, "LegitScaffold", () -> config.detection.legitScaffold,
            value -> { config.detection.legitScaffold = value; save(); }));
        anticheat.add(new BooleanSettingComponent(fonts, "NoFall", () -> config.detection.noFall,
            value -> { config.detection.noFall = value; save(); }));
        anticheat.add(new BooleanSettingComponent(fonts, "NoSlow", () -> config.detection.noSlow,
            value -> { config.detection.noSlow = value; save(); }));
        anticheat.add(new BooleanSettingComponent(fonts, "Scaffold", () -> config.detection.scaffold,
            value -> { config.detection.scaffold = value; save(); }));
        anticheat.add(new BooleanSettingComponent(fonts, "Protocol", () -> config.detection.protocol,
            value -> { config.detection.protocol = value; save(); }));
        anticheat.add(new BooleanSettingComponent(fonts, "Fast Mine", () -> config.detection.fastMine,
            value -> { config.detection.fastMine = value; save(); }));
        anticheat.add(new BooleanSettingComponent(fonts, "IllegalAngles", () -> config.detection.illegalAngles,
            value -> { config.detection.illegalAngles = value; save(); }).visibleWhen(() -> SHOW_NEW_ANTICHEAT_CHECKS));
        anticheat.add(new BooleanSettingComponent(fonts, "AutoArmor", () -> config.detection.autoArmor,
            value -> { config.detection.autoArmor = value; save(); }).visibleWhen(() -> SHOW_NEW_ANTICHEAT_CHECKS));
        anticheat.add(new BooleanSettingComponent(fonts, "Snap Rotations", () -> config.detection.snapRotations,
            value -> { config.detection.snapRotations = value; save(); }));
        anticheat.add(new BooleanSettingComponent(fonts, "Aim Movement", () -> config.detection.aimMovement,
            value -> { config.detection.aimMovement = value; save(); }));
        anticheat.add(new BooleanSettingComponent(fonts, "Stasis", () -> config.detection.stasis,
            value -> { config.detection.stasis = value; save(); }));
        anticheat.add(new NumberSettingComponent(fonts, "Flag interval", 0D, 60D, .1D, "s",
            () -> config.detection.flagIntervalSeconds, value -> { config.detection.flagIntervalSeconds = (float) value; save(); }));
        anticheat.add(new BooleanSettingComponent(fonts, "Hide chat alerts", () -> config.detection.hideChatAlerts,
            value -> { config.detection.hideChatAlerts = value; save(); }));
        anticheat.add(new BooleanSettingComponent(fonts, "Ping sound", () -> config.detection.pingSound,
            value -> { config.detection.pingSound = value; save(); }));
        anticheat.add(new TextSettingComponent(fonts, "Ignore players", () -> config.detection.ignoredPlayers,
            value -> { config.detection.ignoredPlayers = value; save(); }, 1024,
            value -> Character.isLetterOrDigit(value) || value == '_' || value == ',' || value == ' '));
        anticheat.add(new BooleanSettingComponent(fonts, "Ignore bots", () -> config.detection.ignoreBots,
            value -> { config.detection.ignoreBots = value; save(); }));
        anticheat.add(new BooleanSettingComponent(fonts, "Bot tab-list filter", () -> config.detection.botTabList,
            value -> { config.detection.botTabList = value; save(); }).visibleWhen(() -> config.detection.ignoreBots));
        anticheat.add(new NumberSettingComponent(fonts, "Bot join delay", 0D, 10D, .1D, "s",
            () -> config.detection.botDelaySeconds, value -> { config.detection.botDelaySeconds = (float) value; save(); })
            .visibleWhen(() -> config.detection.ignoreBots));
        anticheat.add(new BooleanSettingComponent(fonts, "AntiCheat Memory", () -> config.detection.memory,
            value -> { config.detection.memory = value; save(); }));
        anticheat.add(new ActionSettingComponent(fonts, "Saved observations", "Clear", () -> core.anticheatHistory().clear()));
        modules.add(anticheat);

        modules.add(module("prevent-crash", ClickGuiCategory.GAME, "PreventCrash",
            "Blocks oversized explosion/particle packets, invalid potion data, and demo mode", () -> config.detection.preventCrash,
            value -> { config.detection.preventCrash = value; save(); }));
        ModuleComponent hackerAlert = module("hacker-alert", ClickGuiCategory.GAME, "HackerAlert",
            "Flags low-star high-FKDR players and configured name terms", () -> config.detection.hackerAlert,
            value -> { config.detection.hackerAlert = value; save(); });
        modules.add(hackerAlert);

        ModuleComponent snipeAlert = module("snipe-alert", ClickGuiCategory.GAME, "SnipeAlert",
            "Local BedWars advisories for stats, tags, nicks, names, history, and team composition",
            () -> config.snipeAlert.enabled, value -> { config.snipeAlert.enabled = value; save(); });
        snipeAlert.add(new BooleanSettingComponent(fonts, "FKDR", () -> config.snipeAlert.fkdr,
            value -> { config.snipeAlert.fkdr = value; save(); }));
        snipeAlert.add(new NumberSettingComponent(fonts, "FKDR threshold", 1D, 50D, .5D, "x",
            () -> config.snipeAlert.fkdrThreshold, value -> { config.snipeAlert.fkdrThreshold = value; save(); }));
        snipeAlert.add(new BooleanSettingComponent(fonts, "Tags", () -> config.snipeAlert.tags,
            value -> { config.snipeAlert.tags = value; save(); }));
        snipeAlert.add(new BooleanSettingComponent(fonts, "Nick status", () -> config.snipeAlert.nick,
            value -> { config.snipeAlert.nick = value; save(); }));
        snipeAlert.add(new BooleanSettingComponent(fonts, "Name patterns", () -> config.snipeAlert.nameLayout,
            value -> { config.snipeAlert.nameLayout = value; save(); }));
        snipeAlert.add(new BooleanSettingComponent(fonts, "Recent name history", () -> config.snipeAlert.nameHistory,
            value -> { config.snipeAlert.nameHistory = value; save(); }));
        snipeAlert.add(new BooleanSettingComponent(fonts, "4s team stats", () -> config.snipeAlert.teamStats,
            value -> { config.snipeAlert.teamStats = value; save(); }));
        snipeAlert.add(new BooleanSettingComponent(fonts, "Gear timing", () -> config.snipeAlert.gearTiming,
            value -> { config.snipeAlert.gearTiming = value; save(); }));
        snipeAlert.add(new BooleanSettingComponent(fonts, "Fresh accounts", () -> config.snipeAlert.freshAccounts,
            value -> { config.snipeAlert.freshAccounts = value; save(); }));
        modules.add(snipeAlert);

        ModuleComponent itemAlerts = module("item-alerts", ClickGuiCategory.GAME, "ItemAlerts",
            "Active BedWars only; alerts once per player and item per match, combining enchanted sword discoveries",
            () -> config.itemAlerts.enabled, value -> { config.itemAlerts.enabled = value; save(); });
        itemAlerts.add(new BooleanSettingComponent(fonts, "Obsidian", () -> config.itemAlerts.obsidian,
            value -> { config.itemAlerts.obsidian = value; save(); }));
        itemAlerts.add(new BooleanSettingComponent(fonts, "Iron / Diamond swords", () -> config.itemAlerts.swords,
            value -> { config.itemAlerts.swords = value; save(); }));
        itemAlerts.add(new BooleanSettingComponent(fonts, "Ender Pearls", () -> config.itemAlerts.pearls,
            value -> { config.itemAlerts.pearls = value; save(); }));
        itemAlerts.add(new BooleanSettingComponent(fonts, "Potions", () -> config.itemAlerts.potions,
            value -> { config.itemAlerts.potions = value; save(); }));
        itemAlerts.add(new BooleanSettingComponent(fonts, "Fireballs", () -> config.itemAlerts.fireballs,
            value -> { config.itemAlerts.fireballs = value; save(); }));
        itemAlerts.add(new BooleanSettingComponent(fonts, "Sharpness", () -> config.itemAlerts.sharpness,
            value -> { config.itemAlerts.sharpness = value; save(); }));
        modules.add(itemAlerts);

        ModuleComponent armorAlerts = module("armor-alerts", ClickGuiCategory.GAME, "ArmorAlerts",
            "Active BedWars only; announces visible armor once per player and material per match",
            () -> config.armorAlerts.enabled, value -> { config.armorAlerts.enabled = value; save(); });
        armorAlerts.add(new BooleanSettingComponent(fonts, "Iron armor", () -> config.armorAlerts.iron,
            value -> { config.armorAlerts.iron = value; save(); }));
        armorAlerts.add(new BooleanSettingComponent(fonts, "Diamond armor", () -> config.armorAlerts.diamond,
            value -> { config.armorAlerts.diamond = value; save(); }));
        modules.add(armorAlerts);

        ModuleComponent resources = module("resource-count", ClickGuiCategory.GAME, "Resource Count",
            "Atmosphere panel showing Emeralds, Diamonds, Iron, and Gold in your inventory",
            () -> config.resourceCount.enabled, value -> { config.resourceCount.enabled = value; save(); });
        resources.add(new NumberSettingComponent(fonts, "Scale", 50D, 200D, 5D, "%",
            () -> config.resourceCount.scale * 100D, value -> { config.resourceCount.scale = (float) (value / 100D); save(); }));
        resources.add(new ActionSettingComponent(fonts, "Position", "Move HUD",
            () -> Minecraft.getMinecraft().displayGuiScreen(new HudEditorScreen(parent, HudEditorScreen.Target.RESOURCES))));
        modules.add(resources);

        ModuleComponent effects = module("status-effects", ClickGuiCategory.GAME, "Status Effects",
            "Compact active potion effects with levels and remaining time; hides when empty",
            () -> config.statusEffects.enabled, value -> { config.statusEffects.enabled = value; save(); });
        effects.add(new NumberSettingComponent(fonts, "Scale", 50D, 200D, 5D, "%",
            () -> config.statusEffects.scale * 100D, value -> { config.statusEffects.scale = (float) (value / 100D); save(); }));
        effects.add(new ActionSettingComponent(fonts, "Position", "Move HUD",
            () -> Minecraft.getMinecraft().displayGuiScreen(new HudEditorScreen(parent, HudEditorScreen.Target.STATUS_EFFECTS))));
        modules.add(effects);

        ModuleComponent bedTracker = module("bed-tracker", ClickGuiCategory.GAME, "Bed Tracker",
            "Finds your own bed at spawn and shows its distance and status on the HUD",
            () -> config.bedDistance.enabled, value -> { config.bedDistance.enabled = value; save(); });
        bedTracker.add(new BooleanSettingComponent(fonts, "Show HUD", () -> config.bedDistance.hud,
            value -> { config.bedDistance.hud = value; save(); }));
        bedTracker.add(new NumberSettingComponent(fonts, "Scale", 50D, 200D, 5D, "%",
            () -> config.bedDistance.scale * 100D, value -> { config.bedDistance.scale = (float) (value / 100D); save(); })
            .visibleWhen(() -> config.bedDistance.hud));
        bedTracker.add(new ActionSettingComponent(fonts, "Position", "Move HUD",
            () -> Minecraft.getMinecraft().displayGuiScreen(new HudEditorScreen(parent, HudEditorScreen.Target.BED_TRACKER)))
            .visibleWhen(() -> config.bedDistance.hud));
        bedTracker.add(new ActionSettingComponent(fonts, "Own bed", "Find bed here",
            () -> core.bedTracker().findHere(Minecraft.getMinecraft(), core.equipmentGame())));
        modules.add(bedTracker);

        ModuleComponent teams = module("teams", ClickGuiCategory.GAME, "Teams",
            "Recognises teammates and party members; AntiCheat, ItemAlerts, and ArmorAlerts ignore them",
            () -> config.teams.enabled, value -> { config.teams.enabled = value; save(); });
        teams.add(new BooleanSettingComponent(fonts, "Fade close teammates", () -> config.teams.fadeCloseTeammates,
            value -> { config.teams.fadeCloseTeammates = value; save(); }));
        modules.add(teams);

        ModuleComponent packetTest = module("packet-test", ClickGuiCategory.CLIENT, "Packet Test",
            "TESTING ONLY: May result in a server ban. Use only on authorized servers.",
            () -> dev.myah.core.PacketTestService.enabled, value -> dev.myah.core.PacketTestService.enabled = value);
        packetTest.add(new NumberSettingComponent(fonts, "Minimum interval", 1D, 200D, 1D, " ticks",
            () -> (double) dev.myah.core.PacketTestService.minIntervalTicks, value -> {
                dev.myah.core.PacketTestService.minIntervalTicks = (int) value;
                dev.myah.core.PacketTestService.maxIntervalTicks = Math.max(dev.myah.core.PacketTestService.maxIntervalTicks, (int) value);
            }));
        packetTest.add(new NumberSettingComponent(fonts, "Maximum interval", 1D, 200D, 1D, " ticks",
            () -> (double) dev.myah.core.PacketTestService.maxIntervalTicks, value -> {
                dev.myah.core.PacketTestService.maxIntervalTicks = (int) value;
                dev.myah.core.PacketTestService.minIntervalTicks = Math.min(dev.myah.core.PacketTestService.minIntervalTicks, (int) value);
            }));
        String[] packetNames = {"C02 Interact", "C03 Ground", "C04 Position", "C05 Look", "C06 Position and look", "C07 Digging", "C08 Placement", "C02 Attack", "C07 Start breaking", "C07 Abort breaking", "C07 Finish breaking", "C09 Held slot", "C0A Swing", "C0B Start sneaking", "C0B Stop sneaking", "C0B Start sprinting", "C0B Stop sprinting", "C0C Input", "C13 Abilities", "C16 Request stats"};
        for (int i = 0; i < packetNames.length; i++) {
            final int index = i;
            packetTest.add(new BooleanSettingComponent(fonts, packetNames[i],
                () -> dev.myah.core.PacketTestService.packets[index],
                value -> dev.myah.core.PacketTestService.packets[index] = value));
        }
        modules.add(packetTest);

        ModuleComponent worldChanger = module("world-changer", ClickGuiCategory.CLIENT, "World Changer",
            "Choose local weather and sky time; Server follows the server's setting",
            () -> config.worldChanger.enabled, value -> { config.worldChanger.enabled = value; save(); });
        worldChanger.add(new ModeSettingComponent(fonts, "Weather", Arrays.asList("Server", "Clear", "Rain", "Thunder"),
            () -> config.worldChanger.weather, value -> { config.worldChanger.weather = value; save(); }));
        worldChanger.add(new ModeSettingComponent(fonts, "Time", Arrays.asList("Server", "Sunrise", "Day", "Sunset", "Night", "Custom"),
            () -> config.worldChanger.time, value -> { config.worldChanger.time = value; save(); }));
        worldChanger.add(new NumberSettingComponent(fonts, "Custom time", 0D, 23999D, 1D, " ticks",
            () -> (double) config.worldChanger.customTime, value -> { config.worldChanger.customTime = (int) value; save(); })
            .visibleWhen(() -> "Custom".equals(config.worldChanger.time)));
        modules.add(worldChanger);

        ModuleComponent sessionStats = module("session-stats", ClickGuiCategory.GAME, "Session Stats",
            "Kills, beds, games entered, and unique players successfully checked this Minecraft session",
            () -> config.sessionStats.enabled, value -> { config.sessionStats.enabled = value; save(); });
        sessionStats.add(new ActionSettingComponent(fonts, "Position", "Move HUD",
            () -> Minecraft.getMinecraft().displayGuiScreen(new HudEditorScreen(parent, HudEditorScreen.Target.SESSION))));
        sessionStats.add(new ActionSettingComponent(fonts, "Reset session", "Reset", () -> core.sessionStats().reset()));
        modules.add(sessionStats);

        ModuleComponent tabStats = module("tab-stats", ClickGuiCategory.GAME, "Tab Stats",
            "Shows FKDR and winstreak after names in the tab list",
            () -> config.tabStats.enabled, value -> { config.tabStats.enabled = value; save(); });
        tabStats.add(new BooleanSettingComponent(fonts, "Stars", () -> config.tabStats.stars,
            value -> { config.tabStats.stars = value; save(); }));
        tabStats.add(new BooleanSettingComponent(fonts, "FKDR", () -> config.tabStats.fkdr,
            value -> { config.tabStats.fkdr = value; save(); }));
        tabStats.add(new BooleanSettingComponent(fonts, "KDR", () -> config.tabStats.kdr,
            value -> { config.tabStats.kdr = value; save(); }));
        tabStats.add(new BooleanSettingComponent(fonts, "Winstreak", () -> config.tabStats.winstreak,
            value -> { config.tabStats.winstreak = value; save(); }));
        tabStats.add(new BooleanSettingComponent(fonts, "Mark nicked players", () -> config.tabStats.nicked,
            value -> { config.tabStats.nicked = value; save(); }));
        modules.add(tabStats);

        ModuleComponent performance = module("performance", ClickGuiCategory.CLIENT, "Performance",
            "Lunar/Badlion-style FPS savers: unfocused FPS cap, entity culling, particle cap",
            () -> config.performance.enabled, value -> { config.performance.enabled = value; save(); });
        performance.add(new BooleanSettingComponent(fonts, "Limit FPS when unfocused", () -> config.performance.limitUnfocused,
            value -> { config.performance.limitUnfocused = value; save(); }));
        performance.add(new NumberSettingComponent(fonts, "Unfocused FPS", 5D, 120D, 5D, "",
            () -> config.performance.unfocusedFps, value -> { config.performance.unfocusedFps = (int) value; save(); })
            .visibleWhen(() -> config.performance.limitUnfocused));
        performance.add(new NumberSettingComponent(fonts, "Mob render distance", 16D, 128D, 4D, " blocks",
            () -> config.performance.mobDistance, value -> { config.performance.mobDistance = (int) value; save(); }));
        performance.add(new NumberSettingComponent(fonts, "Armor stand distance", 8D, 128D, 4D, " blocks",
            () -> config.performance.armorStandDistance, value -> { config.performance.armorStandDistance = (int) value; save(); }));
        performance.add(new BooleanSettingComponent(fonts, "Skip hidden armor stands", () -> config.performance.hideHiddenArmorStands,
            value -> { config.performance.hideHiddenArmorStands = value; save(); }));
        performance.add(new NumberSettingComponent(fonts, "Name tag distance", 8D, 64D, 4D, " blocks",
            () -> config.performance.nameTagDistance, value -> { config.performance.nameTagDistance = (int) value; save(); }));
        performance.add(new NumberSettingComponent(fonts, "Particle cap", 100D, 4000D, 100D, "",
            () -> config.performance.particleCap, value -> { config.performance.particleCap = (int) value; save(); }));
        if (!dev.myah.core.ClientIdentity.isOneClient()) modules.add(performance); // blocked on OneClient

        ModuleComponent media = module("media-display", ClickGuiCategory.CLIENT, "Media Display",
            "Now playing from Spotify, YouTube, or any desktop media player",
            () -> config.musicHud.enabled, value -> { config.musicHud.enabled = value; save(); });
        media.add(new ModeSettingComponent(fonts, "Mode", MyahConfig.SUPPORTED_MEDIA_MODES,
            () -> config.musicHud.theme, value -> { config.musicHud.theme = value; save(); }));
        media.add(new BooleanSettingComponent(fonts, "Album artwork",
            () -> config.musicHud.artwork, value -> { config.musicHud.artwork = value; save(); }));
        media.add(new BooleanSettingComponent(fonts, "Show when paused",
            () -> config.musicHud.showWhenPaused, value -> { config.musicHud.showWhenPaused = value; save(); }));
        media.add(new NumberSettingComponent(fonts, "Scale", .7D, 1.5D, .05D, "x",
            () -> (double) config.musicHud.scale, value -> { config.musicHud.scale = (float) value; save(); }));
        media.add(new NumberSettingComponent(fonts, "Opacity", 90D, 240D, 5D, "",
            () -> (double) config.musicHud.opacity, value -> { config.musicHud.opacity = (int) value; save(); }));
        media.add(new ActionSettingComponent(fonts, "Position", "Move HUD",
            () -> Minecraft.getMinecraft().displayGuiScreen(new HudEditorScreen(parent, HudEditorScreen.Target.MEDIA))));
        modules.add(media);

        ModuleComponent party = module("party-automation", ClickGuiCategory.GAME, "Party Automation",
            "Invites and accepts myah friends on Hypixel",
            () -> config.automation.autoPartyInvite || config.automation.autoPartyAccept,
            value -> { config.automation.autoPartyInvite = value; config.automation.autoPartyAccept = value; save(); });
        party.add(new BooleanSettingComponent(fonts, "Invite friends who join",
            () -> config.automation.autoPartyInvite, value -> { config.automation.autoPartyInvite = value; save(); }));
        party.add(new BooleanSettingComponent(fonts, "Accept invites from friends",
            () -> config.automation.autoPartyAccept, value -> { config.automation.autoPartyAccept = value; save(); }));
        modules.add(party);

        ModuleComponent splitReminder = module("split-reminder", ClickGuiCategory.GAME, "Split Reminder",
            "Team modes: reminds you to split when you and a teammate die together",
            () -> config.automation.splitReminder, value -> { config.automation.splitReminder = value; save(); });
        modules.add(splitReminder);

        ModuleComponent autoGg = module("auto-gg", ClickGuiCategory.GAME, "Auto GG",
            "Sends gg when a BedWars game ends",
            () -> config.automation.autoGg, value -> { config.automation.autoGg = value; save(); });
        modules.add(autoGg);

        ModuleComponent autoGl = module("auto-gl", ClickGuiCategory.GAME, "Auto GL",
            "Sends gl hf when a BedWars game starts",
            () -> config.automation.autoGl, value -> { config.automation.autoGl = value; save(); });
        modules.add(autoGl);

        ModuleComponent partyNotifier = module("party-notifier", ClickGuiCategory.GAME, "Party Notifier",
            "Sends party notices for selected local game events",
            () -> config.automation.partyNotifier, value -> { config.automation.partyNotifier = value; save(); });
        partyNotifier.add(new BooleanSettingComponent(fonts, "Trap alerts",
            () -> config.automation.partyOnTrap, value -> { config.automation.partyOnTrap = value; save(); })
            .visibleWhen(() -> config.automation.partyNotifier));
        partyNotifier.add(new BooleanSettingComponent(fonts, "Bed timer",
            () -> config.automation.partyOnBedTimer, value -> { config.automation.partyOnBedTimer = value; save(); })
            .visibleWhen(() -> config.automation.partyNotifier));
        modules.add(partyNotifier);
        partyNotifier.add(new BooleanSettingComponent(fonts, "AntiCheat alerts", () -> config.automation.partyOnAnticheat,
            value -> { config.automation.partyOnAnticheat = value; save(); }));

        modules.add(module("party-utils", ClickGuiCategory.GAME, "PartyUtils",
            "Responds to !rq, !stats, !p, and !help in Party chat",
            () -> config.automation.partyUtils, value -> { config.automation.partyUtils = value; save(); }));

        ModuleComponent hypixel = module("hypixel", ClickGuiCategory.INTEGRATIONS, "Hypixel Statistics",
            "Always enabled with Stats Overlay. Choose Myah, Hypixel, Prism, or Aurora statistics",
            () -> core.hypixel().isEnabled(), value -> { config.providers.hypixelEnabled = value; save(); });
        hypixel.add(new ModeSettingComponent(fonts, "Stats API", MyahConfig.SUPPORTED_STATS_APIS,
            () -> config.providers.statsApi, value -> { config.providers.statsApi = value; core.hypixel().clearCache(); save(); }));
        hypixel.add(new BooleanSettingComponent(fonts, "Rotate Prism proxies",
            () -> config.providers.prismProxyRotation,
            value -> { config.providers.prismProxyRotation = value; core.hypixel().clearCache(); save(); })
            .visibleWhen(() -> MyahConfig.STATS_API_PRISM.equals(config.providers.statsApi)));
        hypixel.add(new TextSettingComponent(fonts, "Prism proxy list file", () -> config.providers.prismProxyFile,
            value -> { config.providers.prismProxyFile = value; core.hypixel().clearCache(); save(); }, 180,
            character -> character >= ' ' && character != '\u007f')
            .visibleWhen(() -> MyahConfig.STATS_API_PRISM.equals(config.providers.statsApi)
                && config.providers.prismProxyRotation));
        hypixel.add(new NumberSettingComponent(fonts, "Cache duration", 30D, 600D, 30D, " s",
            () -> config.providers.statsTtlMs / 1000D,
            value -> { config.providers.statsTtlMs = Math.round(value * 1000D); save(); }));
        hypixel.add(new ActionSettingComponent(fonts, "API credential", "Configure",
            () -> Minecraft.getMinecraft().displayGuiScreen(new ApiSetupScreen(parent))));
        hypixel.add(new ActionSettingComponent(fonts, "Credential status", "Validate", () -> core.validateConfiguredCredentials()));
        modules.add(hypixel);

        ModuleComponent users = module("myah-users", ClickGuiCategory.INTEGRATIONS, "myah Users",
            "Optional account presence for seeing other myah users", null, null);
        users.add(new ActionSettingComponent(fonts, "Account", "Configure",
            () -> Minecraft.getMinecraft().displayGuiScreen(new UserSetupScreen(parent))));
        users.add(new ActionSettingComponent(fonts, "Friends", "Open",
            () -> Minecraft.getMinecraft().displayGuiScreen(new FriendsScreen(parent))));
        users.add(new BooleanSettingComponent(fonts, "ViewOtherUsers",
            () -> config.users.viewOtherUsers, value -> { config.users.viewOtherUsers = value; save(); }));
        users.add(new BooleanSettingComponent(fonts, "Show myah usernames",
            () -> config.users.showUsernames, value -> { config.users.showUsernames = value; save(); })
            .visibleWhen(() -> config.users.viewOtherUsers));
        users.add(new BooleanSettingComponent(fonts, "Share cosmetics",
            () -> config.users.shareCosmetics, value -> { config.users.shareCosmetics = value; save(); })
            .visibleWhen(() -> core.users().isSignedIn()));
        users.add(new BooleanSettingComponent(fonts, "IRC (# chat)",
            () -> core.users().isIrcEnabled(), value -> { config.users.ircEnabled = value && core.users().isSignedIn(); save(); })
            .visibleWhen(() -> core.users().isSignedIn()));
        modules.add(users);

        ModuleComponent updater = module("auto-updater", ClickGuiCategory.INTEGRATIONS, "AutoUpdater",
            "Checks a configured signed release manifest", () -> config.updates.enabled,
            value -> { config.updates.enabled = value; save(); });
        updater.add(new ActionSettingComponent(fonts, "Check now", "Check", () -> core.updates().check()));
        updater.add(new ActionSettingComponent(fonts, "Download", "Download", () -> core.updates().download())
            .visibleWhen(() -> core.updates().available() != null));
        updater.add(new BooleanSettingComponent(fonts, "Auto stage", () -> config.updates.autoInstall,
            value -> { config.updates.autoInstall = value; save(); }));
        modules.add(updater);

        ModuleComponent discord = module("discord", ClickGuiCategory.INTEGRATIONS, "Discord RPC",
            "Optional local Discord rich presence", () -> config.discord.enabled,
            value -> { config.discord.enabled = value; save(); });
        discord.add(new ActionSettingComponent(fonts, "Connection", "Test", () -> core.discord().test()));
        discord.add(new BooleanSettingComponent(fonts, "Show status", () -> config.discord.showStatus,
            value -> { config.discord.showStatus = value; save(); }));
        discord.add(new BooleanSettingComponent(fonts, "Show server", () -> config.discord.showServer,
            value -> { config.discord.showServer = value; save(); }));
        discord.add(new BooleanSettingComponent(fonts, "Show username", () -> config.discord.showUsername,
            value -> { config.discord.showUsername = value; save(); }));
        modules.add(discord);

        ModuleComponent urchin = module("urchin", ClickGuiCategory.INTEGRATIONS, "Urchin Blacklist",
            "Signed-in Myah relay by default, with an optional personal Urchin key",
            () -> config.providers.urchinEnabled, value -> { config.providers.urchinEnabled = value; save(); });
        urchin.add(new BooleanSettingComponent(fonts, "Use own API key",
            () -> config.providers.urchinUseOwnKey, value -> {
                config.providers.urchinUseOwnKey = value;
                core.urchin().clearCache();
                save();
            }));
        urchin.add(new NumberSettingComponent(fonts, "Cache duration", 60D, 900D, 30D, " s",
            () -> config.providers.flagsTtlMs / 1000D,
            value -> { config.providers.flagsTtlMs = Math.round(value * 1000D); save(); }));
        urchin.add(new ActionSettingComponent(fonts, "Personal API key", "Configure",
            () -> {
                config.providers.urchinUseOwnKey = true;
                save();
                core.urchin().clearCache();
                Minecraft.getMinecraft().displayGuiScreen(new ApiSetupScreen(parent));
            }));
        modules.add(urchin);

        ModuleComponent cosmetics = module("cosmetics", ClickGuiCategory.CLIENT, "Cosmetics",
            "Capes and animated wings; signed-in users can share built-in styles",
            () -> config.cosmetics.enabled, value -> { config.cosmetics.enabled = value; save(); });
        cosmetics.add(new ActionSettingComponent(fonts, "Capes and wings", "Wardrobe",
            () -> Minecraft.getMinecraft().displayGuiScreen(new CosmeticsScreen(parent))));
        modules.add(cosmetics);

        modules.add(module("cloth-capes", ClickGuiCategory.CLIENT, "Cloth Capes",
            "Flexible capes with movement, turning, and gentle cloth flutter",
            () -> config.cosmetics.clothCapes, value -> { config.cosmetics.clothCapes = value; save(); }));

        modules.add(module("rainbow-chat", ClickGuiCategory.CLIENT, "Rainbow myah Chat",
            "Restrained color treatment for local myah messages",
            () -> config.appearance.rainbowChat, value -> { config.appearance.rainbowChat = value; save(); }));

        ModuleComponent font = module("ui-font", ClickGuiCategory.CLIENT, "UI Font",
            "Choose a local UI typeface", null, null);
        font.add(new ModeSettingComponent(fonts, "Family", MyahConfig.SUPPORTED_FONTS,
            () -> config.appearance.font, value -> { config.appearance.font = value; save(); }));
        font.add(new TextSettingComponent(fonts, "Custom TTF/OTF", () -> config.appearance.customFontFile,
            value -> { config.appearance.customFontFile = value; save(); }, 96,
            value -> value >= ' ' && value != '\\' && value != '/' && value != ':')
            .visibleWhen(() -> "Custom".equals(config.appearance.font)));
        modules.add(font);

        modules.add(module("connection-alerts", ClickGuiCategory.CLIENT, "Connection Alerts",
            "Local chat alerts for ping spikes, packet stalls, disconnects, and server changes",
            () -> config.connectionAlerts.enabled, value -> { config.connectionAlerts.enabled = value; save(); }));

        modules.add(module("height-limit", ClickGuiCategory.CLIENT, "HeightLimit",
            "Shows how many blocks remain before the Y 256 build limit",
            () -> config.utilities.heightLimit, value -> { config.utilities.heightLimit = value; save(); }));

        ModuleComponent freelook = module("freelook", ClickGuiCategory.CLIENT, "Freelook",
            "Hold a key to move the local camera without changing your facing direction",
            () -> config.utilities.freelook, value -> { config.utilities.freelook = value; save(); });
        freelook.add(new KeybindSettingComponent(fonts, "Hold key",
            () -> config.utilities.freelookKey, value -> { config.utilities.freelookKey = value; save(); }));
        modules.add(freelook);

        ModuleComponent fps = module("fps-spoofer", ClickGuiCategory.CLIENT, "FPS Spoofer",
            "Changes the FPS shown in F3 and the myah debug HUD",
            () -> config.utilities.fpsSpoofer, value -> { config.utilities.fpsSpoofer = value; save(); });
        fps.add(new NumberSettingComponent(fonts, "Displayed FPS", 1D, 10000D, 1D, " FPS",
            () -> config.utilities.spoofedFps, value -> { config.utilities.spoofedFps = (int) Math.round(value); save(); }));
        modules.add(fps);

        modules.add(module("hit-reg", ClickGuiCategory.CLIENT, "HitReg",
            "Reports missing client-side hit confirmation for a crosshair-targeted player",
            () -> config.utilities.hitReg, value -> { config.utilities.hitReg = value; save(); }));

        modules.add(module("auto-compass", ClickGuiCategory.GAME, "AutoCompass",
            "Moves your hotbar compass only in your inventory or an ender chest during BedWars",
            () -> config.utilities.autoCompass, value -> { config.utilities.autoCompass = value; save(); }));

        ModuleComponent freeCompass = module("free-compass", ClickGuiCategory.GAME, "FreeCompass",
            "Shows a local direction indicator toward a selected nearby player",
            () -> config.utilities.freeCompass, value -> { config.utilities.freeCompass = value; save(); });
        freeCompass.add(new TextSettingComponent(fonts, "Target player",
            () -> config.utilities.freeCompassTarget,
            value -> { config.utilities.freeCompassTarget = value; save(); }, 16,
            character -> Character.isLetterOrDigit(character) || character == '_'));
        freeCompass.add(new ActionSettingComponent(fonts, "Nearby players", "Choose", () ->
            Minecraft.getMinecraft().displayGuiScreen(new dev.myah.ui.screen.CompassTargetScreen(parent))));
        modules.add(freeCompass);

        modules.add(module("anti-misplace", ClickGuiCategory.GAME, "AntiMisplace",
            "Only allows obsidian placement next to a bed",
            () -> config.utilities.antiMisplace, value -> { config.utilities.antiMisplace = value; save(); }));

        modules.add(module("anti-multi-purchase", ClickGuiCategory.GAME, "AntiMultiPurchase",
            "In chest menus (not chests or ender chests), Shift+left-click is needed to take a second copy of a unique item you already have",
            () -> config.utilities.antiMultiPurchase, value -> { config.utilities.antiMultiPurchase = value; save(); }));

        ModuleComponent itemGlow = module("item-glow", ClickGuiCategory.CLIENT, "Item Glow",
            "First-person bloom on swords and selected held items",
            () -> config.visuals.itemGlow, value -> { config.visuals.itemGlow = value; save(); });
        itemGlow.add(new BooleanSettingComponent(fonts, "Swords", () -> config.visuals.glowSwords,
            value -> { config.visuals.glowSwords = value; save(); }));
        itemGlow.add(new TextSettingComponent(fonts, "Selected item IDs (comma separated)", () -> config.visuals.glowItems,
            value -> { config.visuals.glowItems = value; save(); }, 512,
            character -> Character.isLetterOrDigit(character) || "_:,.-/ ".indexOf(character) >= 0));
        itemGlow.add(new ActionSettingComponent(fonts, "Select held item", "Add", () -> {
            net.minecraft.item.ItemStack held = Minecraft.getMinecraft().thePlayer == null ? null : Minecraft.getMinecraft().thePlayer.getHeldItem();
            if (held == null) { dev.myah.chat.MyahChat.info("Hold an item to add it to Item Glow."); return; }
            net.minecraft.util.ResourceLocation name = net.minecraft.item.Item.itemRegistry.getNameForObject(held.getItem());
            if (name != null && !config.visuals.selectsItem(name.toString(), false)) {
                config.visuals.glowItems = config.visuals.glowItems.trim().isEmpty() ? name.toString() : config.visuals.glowItems + ", " + name;
                save();
            }
        }));
        itemGlow.add(new TextSettingComponent(fonts, "Glow color (hex)", () -> config.visuals.glowColor,
            value -> { config.visuals.glowColor = value; save(); }, 7,
            character -> Character.digit(character, 16) >= 0 || character == '#'));
        itemGlow.add(new NumberSettingComponent(fonts, "Glow size", 1D, 20D, 1D, " px",
            () -> config.visuals.glowRadius, value -> { config.visuals.glowRadius = (float) value; save(); }));
        itemGlow.add(new NumberSettingComponent(fonts, "Intensity", .1D, 2D, .1D, "x",
            () -> config.visuals.glowIntensity, value -> { config.visuals.glowIntensity = (float) value; save(); }));
        modules.add(itemGlow);

        ModuleComponent viewModel = module("view-model", ClickGuiCategory.CLIENT, "ViewModel",
            "Adjusts the size and position of items in your first-person view",
            () -> config.utilities.viewModel, value -> { config.utilities.viewModel = value; save(); });
        viewModel.add(new NumberSettingComponent(fonts, "Scale", .5D, 1.5D, .05D, "x",
            () -> config.utilities.viewModelScale,
            value -> { config.utilities.viewModelScale = (float) value; save(); }));
        viewModel.add(new NumberSettingComponent(fonts, "Position X", -1D, 1D, .05D, "",
            () -> config.utilities.viewModelX,
            value -> { config.utilities.viewModelX = (float) value; save(); }));
        viewModel.add(new NumberSettingComponent(fonts, "Position Y", -1D, 1D, .05D, "",
            () -> config.utilities.viewModelY,
            value -> { config.utilities.viewModelY = (float) value; save(); }));
        viewModel.add(new NumberSettingComponent(fonts, "Position Z", -1D, 1D, .05D, "",
            () -> config.utilities.viewModelZ,
            value -> { config.utilities.viewModelZ = (float) value; save(); }));
        modules.add(viewModel);

        ModuleComponent animations = module("animations", ClickGuiCategory.CLIENT, "Animations",
            "Old first-person animations: swing while blocking, eating, drinking or drawing a bow (visual only)",
            () -> config.utilities.animations, value -> { config.utilities.animations = value; save(); });
        animations.add(new ModeSettingComponent(fonts, "Style", MyahConfig.SUPPORTED_ANIMATION_STYLES,
            () -> config.utilities.animationStyle, value -> { config.utilities.animationStyle = value; save(); }));
        modules.add(animations);

        modules.add(module("no-hurt-cam", ClickGuiCategory.CLIENT, "NoHurtCam",
            "Removes the camera and hand shake when you take damage",
            () -> config.utilities.noHurtCam, value -> { config.utilities.noHurtCam = value; save(); }));

        ModuleComponent rankFaker = module("rank-faker", ClickGuiCategory.CLIENT, "RankFaker",
            "Shows your chosen rank in tab, name tags, and chat on any server",
            () -> config.fakers.rankFaker, value -> { config.fakers.rankFaker = value; save(); });
        rankFaker.add(new ModeSettingComponent(fonts, "Fake rank", MyahConfig.SUPPORTED_FAKE_RANKS,
            () -> config.fakers.fakeRank, value -> { config.fakers.fakeRank = value; save(); }));
        rankFaker.add(new TextSettingComponent(fonts, "Custom rank", () -> config.fakers.customRank,
            value -> { config.fakers.customRank = value; save(); }, 16,
            value -> Character.isLetterOrDigit(value) || value == '+' || value == '_' || value == '-')
            .visibleWhen(() -> MyahConfig.FAKE_RANK_CUSTOM.equals(config.fakers.fakeRank)));
        modules.add(rankFaker);

        ModuleComponent starFaker = module("star-faker", ClickGuiCategory.CLIENT, "StarFaker",
            "Locally replaces your verified BedWars star display",
            () -> config.fakers.starFaker, value -> { config.fakers.starFaker = value; save(); });
        starFaker.add(new NumberSettingComponent(fonts, "Fake stars", 1D, 1000D, 1D, "",
            () -> config.fakers.fakeStars, value -> { config.fakers.fakeStars = (int) Math.round(value); save(); }));
        modules.add(starFaker);

        ModuleComponent nickHide = module("nick-hide", ClickGuiCategory.CLIENT, "NickHide",
            "Hides your name in local tab, name tags, chat, and scoreboards across worlds",
            () -> config.fakers.nickHide, value -> { config.fakers.nickHide = value; save(); });
        nickHide.add(new TextSettingComponent(fonts, "Fake name", () -> config.fakers.fakeName,
            value -> { config.fakers.fakeName = value; save(); }));
        modules.add(nickHide);

        ModuleComponent notifications = module("notifications", ClickGuiCategory.CLIENT, "Notifications",
            "Smooth client notification boxes; off by default",
            () -> config.notifications.enabled, value -> {
                config.notifications.enabled = value;
                if (!value) core.notifications().clear();
                save();
            });
        notifications.add(new BooleanSettingComponent(fonts, "Play sound",
            () -> config.notifications.sound, value -> { config.notifications.sound = value; save(); }));
        notifications.add(new BooleanSettingComponent(fonts, "Module toggles", () -> config.watermark.moduleNotices,
            value -> { config.watermark.moduleNotices = value; save(); }));
        notifications.add(new NumberSettingComponent(fonts, "Display duration", 1500D, 10000D, 500D, " ms",
            () -> config.notifications.durationMs, value -> { config.notifications.durationMs = (int) Math.round(value); save(); }));
        modules.add(notifications);

        ModuleComponent developer = module("developer", ClickGuiCategory.CLIENT, "Developer Mode",
            "Local diagnostics and controlled provider simulations",
            () -> config.developer.debug, value -> { config.developer.debug = value; save(); });
        developer.add(new BooleanSettingComponent(fonts, "Debug HUD",
            () -> config.developer.debugHud, value -> { config.developer.debugHud = value; save(); })
            .visibleWhen(() -> config.developer.debug));
        developer.add(new BooleanSettingComponent(fonts, "Mock providers",
            () -> config.developer.mockProviders, value -> { config.developer.mockProviders = value; save(); })
            .visibleWhen(() -> config.developer.debug));
        developer.add(new ModeSettingComponent(fonts, "Mock result", mockModes(),
            () -> config.developer.mockFailure,
            value -> { core.setMockFailure(value); save(); })
            .visibleWhen(() -> config.developer.debug && config.developer.mockProviders));
        developer.add(new ActionSettingComponent(fonts, "Notification renderer", "Test", () -> core.debugNotifications())
            .visibleWhen(() -> config.developer.debug));
        developer.add(new ActionSettingComponent(fonts, "Shared UI controls", "Playground",
            () -> Minecraft.getMinecraft().displayGuiScreen(new ComponentPlaygroundScreen(parent)))
            .visibleWhen(() -> config.developer.debug));
        modules.add(developer);

        ModuleComponent clickGui = module("clickgui", ClickGuiCategory.SETTINGS, "ClickGUI",
            "Window input and navigation preferences", null, null);
        clickGui.add(new ModeSettingComponent(fonts, "Theme", MyahConfig.SUPPORTED_CLICK_GUI_THEMES,
            () -> config.clickGui.theme, value -> {
                config.clickGui.theme = value;
                save();
                // Swap to the chosen layout after this click finishes processing.
                net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(dev.myah.ui.screen.ClickGuiScreens::open);
            }));
        clickGui.add(new ModeSettingComponent(fonts, "Brand logo", MyahConfig.SUPPORTED_BRAND_LOGOS,
            () -> config.clickGui.logo, value -> { config.clickGui.logo = value; save(); }));
        clickGui.add(new BooleanSettingComponent(fonts, "Corner artwork",
            () -> config.clickGui.showArtwork, value -> { config.clickGui.showArtwork = value; save(); }));
        clickGui.add(new KeybindSettingComponent(fonts, "Open menu",
            () -> config.clickGuiKey, value -> { config.clickGuiKey = value; save(); }));
        modules.add(clickGui);

        ModuleComponent screens = module("supporting-screens", ClickGuiCategory.SETTINGS, "Supporting Screens",
            "Open focused setup and positioning tools", null, null);
        screens.add(new ActionSettingComponent(fonts, "Move HUD elements", "HUD Editor",
            () -> Minecraft.getMinecraft().displayGuiScreen(new HudEditorScreen(parent))));
        screens.add(new ActionSettingComponent(fonts, "Provider credentials", "API Setup",
            () -> Minecraft.getMinecraft().displayGuiScreen(new ApiSetupScreen(parent))));
        modules.add(screens);

        return modules;
    }

    private ModuleComponent module(String id, ClickGuiCategory category, String name, String description,
                                   BooleanSupplier enabled, Consumer<Boolean> toggle) {
        Consumer<Boolean> withNotice = toggle == null ? null : value -> {
            toggle.accept(value);
            core.notifications().showToggle(name, value);
        };
        return new ModuleComponent(fonts, id, category, name, description, enabled, withNotice,
            expanded -> setExpanded(id, expanded));
    }

    private void setExpanded(String id, boolean expanded) {
        if (expanded) {
            if (!config.clickGui.expandedModules.contains(id)) config.clickGui.expandedModules.add(id);
        } else {
            config.clickGui.expandedModules.remove(id);
        }
        save();
    }

    private List<String> mockModes() {
        List<String> result = new ArrayList<String>();
        for (MockFailure value : MockFailure.values()) result.add(value.name());
        return result;
    }

    private void save() { core.config().saveSoon(); }
}

