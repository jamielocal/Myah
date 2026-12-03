package dev.myah.alert;

import dev.myah.config.MyahConfig;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Flags visible held stacks against match progress; never infers purchases or unseen inventory. */
final class EarlyItemRule {
    private final MyahConfig config;
    private final Map<UUID, Set<String>> flagged = new HashMap<UUID, Set<String>>();
    private long match = Long.MIN_VALUE;

    EarlyItemRule(MyahConfig config) { this.config = config; }

    void updateGame(EquipmentGameCheck game) {
        if (match != game.match()) { flagged.clear(); match = game.match(); }
    }

    String observe(UUID player, String item, int count, String potion, EquipmentGameCheck game, long now) {
        updateGame(game);
        MyahConfig.ItemAlerts settings = config.itemAlerts;
        if (!game.isAllowed() || !settings.enabled || !settings.earlyFlags || count < settings.earlyMinimumCount) return null;
        String type = type(item);
        if (type == null || !settings.earlyItems.contains(type)) return null;
        long elapsed = game.elapsedMillis(now);
        int beds = game.bedsBroken();
        boolean time = elapsed >= 0L && elapsed <= settings.earlySeconds * 1000L;
        boolean beforeBeds = beds >= 0 && beds < settings.earlyBeds;
        boolean qualifies = "Time".equals(settings.earlyRule) ? time : "Beds".equals(settings.earlyRule) ? beforeBeds
            : "Both".equals(settings.earlyRule) ? time && beforeBeds : time || beforeBeds;
        if (!qualifies) return null;
        String identity = type + ("Potion".equals(type) ? ":" + ItemAlertService.potionIdentity(potion) : "");
        Set<String> seen = flagged.get(player);
        if (seen == null) { seen = new HashSet<String>(); flagged.put(player, seen); }
        if (!seen.add(identity)) return null;
        String label = "Potion".equals(type) ? potion : type;
        String timing = elapsed < 0L ? "" : (elapsed / 60000L) + ":" + String.format(java.util.Locale.ROOT, "%02d", elapsed / 1000L % 60L) + " after start";
        if (beds >= 0) timing += (timing.isEmpty() ? "" : "; ") + beds + " beds broken";
        return "early item flag: " + count + "x " + label + " (" + timing + ")";
    }

    private static String type(String item) {
        if ("minecraft:obsidian".equals(item)) return "Obsidian";
        if ("minecraft:iron_sword".equals(item)) return "Iron Sword";
        if ("minecraft:diamond_sword".equals(item)) return "Diamond Sword";
        if ("minecraft:ender_pearl".equals(item)) return "Ender Pearl";
        if ("minecraft:potion".equals(item)) return "Potion";
        if ("minecraft:fire_charge".equals(item)) return "Fireball";
        return null;
    }

    void reset() { match = Long.MIN_VALUE; flagged.clear(); }
}
