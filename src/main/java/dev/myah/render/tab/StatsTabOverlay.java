package dev.myah.render.tab;

import dev.myah.config.MyahConfig;
import dev.myah.debug.MyahLog;
import dev.myah.player.PlayerTracker;
import dev.myah.player.TrackedPlayer;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.GuiPlayerTabOverlay;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.util.IChatComponent;

/**
 * Vanilla tab list that appends tracked stats to each name. Vanilla sizes columns from
 * {@link #getPlayerName}, so the suffix widens the list without re-implementing its layout.
 * It is only swapped in for a plain vanilla tab list; a tab replaced by another mod is left alone.
 */
public final class StatsTabOverlay extends GuiPlayerTabOverlay {
    private static boolean unavailable;
    private final MyahConfig config;
    private final PlayerTracker players;

    private StatsTabOverlay(Minecraft minecraft, GuiIngame gui, MyahConfig config, PlayerTracker players) {
        super(minecraft, gui);
        this.config = config;
        this.players = players;
    }

    @Override
    public String getPlayerName(NetworkPlayerInfo info) {
        String name = super.getPlayerName(info);
        if (!config.tabStats.enabled || info == null || info.getGameProfile() == null || info.getGameProfile().getId() == null) return name;
        TrackedPlayer player = players.get(info.getGameProfile().getId());
        if (player == null) return name;
        return name + TabStatsFormatter.suffix(player.getStats(), config.tabStats.stars, config.tabStats.fkdr,
            config.tabStats.kdr, config.tabStats.winstreak, config.tabStats.nicked);
    }

    /** Called each client tick; installs once per in-game GUI while the module is enabled. */
    public static void install(Minecraft minecraft, MyahConfig config, PlayerTracker players) {
        if (unavailable || !config.tabStats.enabled || minecraft.ingameGUI == null) return;
        try {
            Field field = tabField();
            if (field == null) { unavailable = true; return; }
            Object current = field.get(minecraft.ingameGUI);
            if (current == null || current.getClass() != GuiPlayerTabOverlay.class) return;
            StatsTabOverlay replacement = new StatsTabOverlay(minecraft, minecraft.ingameGUI, config, players);
            copyComponents(current, replacement);
            field.set(minecraft.ingameGUI, replacement);
        } catch (Throwable failure) {
            unavailable = true;
            MyahLog.warn("Tab Stats could not attach to the tab list", failure);
        }
    }

    private static Field tabField() {
        for (Field field : GuiIngame.class.getDeclaredFields()) {
            if (field.getType() == GuiPlayerTabOverlay.class && !Modifier.isStatic(field.getModifiers())) {
                // An accessible final instance field can be written by reflection.
                field.setAccessible(true);
                return field;
            }
        }
        return null;
    }

    /** Keeps the server-sent header and footer the old instance already received. */
    private static void copyComponents(Object from, Object to) throws IllegalAccessException {
        for (Field field : GuiPlayerTabOverlay.class.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) || field.getType() != IChatComponent.class) continue;
            field.setAccessible(true);
            field.set(to, field.get(from));
        }
    }
}
