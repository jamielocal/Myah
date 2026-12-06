package dev.myah.alert;

import dev.myah.config.MyahConfig;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

/** A bounded, world-scoped queue for explicitly enabled party announcements. */
public final class AlertPartyNotifier {
    private final MyahConfig config;
    private final ArrayDeque<Pending> queue = new ArrayDeque<Pending>();
    private World world;
    private long nextSend;
    private boolean equipmentAllowed;
    private long equipmentMatch = Long.MIN_VALUE;

    public AlertPartyNotifier(MyahConfig config) { this.config = config; }

    public void enqueue(String category, String message) {
        if (!enabled(category) || equipmentCategory(category) && !equipmentAllowed || world == null || queue.size() >= 32) return;
        String text = dev.myah.chat.PartyMessage.local(message);
        for (Pending value : queue) if (value.text.equals(text)) return;
        queue.addLast(new Pending(category, text, System.currentTimeMillis()));
    }

    public void tick(Minecraft minecraft, EquipmentGameCheck game) {
        updateGame(game);
        if (world != minecraft.theWorld) { queue.clear(); world = minecraft.theWorld; nextSend = 0L; }
        if (world == null || minecraft.thePlayer == null || !config.automation.partyNotifier) { queue.clear(); return; }
        long now = System.currentTimeMillis();
        while (!queue.isEmpty()) {
            Pending value = queue.peekFirst();
            if (!enabled(value.category) || now - value.created > 15000L) { queue.removeFirst(); continue; }
            if (now < nextSend) return;
            if (!enabled(value.category)) { queue.removeFirst(); continue; }
            queue.removeFirst();
            dev.myah.chat.LocalChatQueue.local(value.text);
            nextSend = now + 1500L;
            return;
        }
    }

    void updateGame(EquipmentGameCheck game) {
        equipmentAllowed = game.isAllowed();
        if (!equipmentAllowed || equipmentMatch != game.match()) queue.removeIf(value -> equipmentCategory(value.category));
        equipmentMatch = game.match();
    }

    private static boolean equipmentCategory(String category) {
        return "ItemAlerts".equals(category) || "ArmorAlerts".equals(category);
    }

    boolean enabled(String category) {
        if (!config.automation.partyNotifier) return false;
        if ("ItemAlerts".equals(category)) return config.itemAlerts.enabled;
        if ("ArmorAlerts".equals(category)) return config.armorAlerts.enabled;
        return "AntiCheat".equals(category) && config.automation.partyOnAnticheat && config.detection.anticheat;
    }

    /** Category-independent local wording; kept for tests so every category stays consistent. */
    static String local(String category, String message) {
        return dev.myah.chat.PartyMessage.local(message);
    }

    public void reset() { queue.clear(); world = null; nextSend = 0L; equipmentAllowed = false; equipmentMatch = Long.MIN_VALUE; }

    private static final class Pending {
        final String category, text;
        final long created;
        Pending(String category, String text, long created) { this.category = category; this.text = text; this.created = created; }
    }
}
