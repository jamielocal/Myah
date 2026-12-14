package dev.myah.alert;

import dev.myah.config.MyahConfig;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;

/** A bounded, world-scoped queue for explicitly enabled party announcements. */
public final class AlertPartyNotifier {
    private final MyahConfig config;
    private final ArrayDeque<Pending> queue = new ArrayDeque<Pending>();
    private Object world;
    private long nextSend;
    private boolean equipmentAllowed;
    private long equipmentMatch = Long.MIN_VALUE;

    public AlertPartyNotifier(MyahConfig config) { this.config = config; }

    public void enqueue(String category, String message) {
        if (!enabled(category) || equipmentCategory(category) && !equipmentAllowed || world == null || queue.size() >= 32) return;
        String text = command(category, message);
        for (Pending value : queue) if (value.text.equals(text)) return;
        queue.addLast(new Pending(category, text, System.currentTimeMillis()));
    }

    public void tick(Minecraft minecraft, EquipmentGameCheck game) {
        tick(minecraft.theWorld, minecraft.thePlayer != null, game);
    }

    void tick(Object currentWorld, boolean playerPresent, EquipmentGameCheck game) {
        updateGame(game);
        if (world != currentWorld) { queue.clear(); world = currentWorld; nextSend = 0L; }
        if (world == null || !playerPresent || !config.automation.partyNotifier) { queue.clear(); return; }
        long now = System.currentTimeMillis();
        while (!queue.isEmpty()) {
            Pending value = queue.peekFirst();
            if (!enabled(value.category) || now - value.created >= 15000L) { queue.removeFirst(); continue; }
            if (now < nextSend) return;
            if (!enabled(value.category)) { queue.removeFirst(); continue; }
            queue.removeFirst();
            final Object deliveryWorld = world;
            final long deliveryMatch = equipmentMatch;
            dev.myah.chat.LocalChatQueue.send(value.text,
                () -> world == deliveryWorld && enabled(value.category)
                    && (!equipmentCategory(value.category) || equipmentAllowed && equipmentMatch == deliveryMatch),
                15000L - (now - value.created));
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

    /** All announcement categories share the same party-chat formatting. */
    static String command(String category, String message) {
        return dev.myah.chat.PartyMessage.command(message);
    }

    public void reset() { queue.clear(); world = null; nextSend = 0L; equipmentAllowed = false; equipmentMatch = Long.MIN_VALUE; }

    private static final class Pending {
        final String category, text;
        final long created;
        Pending(String category, String text, long created) { this.category = category; this.text = text; this.created = created; }
    }
}
