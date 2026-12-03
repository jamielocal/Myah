package dev.myah.alert;

import dev.myah.chat.MyahChat;
import dev.myah.config.MyahConfig;
import dev.myah.notification.NotificationManager;
import dev.myah.notification.NotificationType;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

public final class ArmorAlertService {
    enum Armor { IRON, DIAMOND }
    private final MyahConfig config;
    private final NotificationManager notifications;
    private final BiConsumer<String, String> party;
    private final Map<UUID, EnumSet<Armor>> seen = new HashMap<UUID, EnumSet<Armor>>();
    private long match = Long.MIN_VALUE;
    private java.util.function.Predicate<EntityPlayer> ignored = player -> false;

    /** Players matching this predicate (teammates while Teams is on) never raise alerts. */
    public void ignore(java.util.function.Predicate<EntityPlayer> ignored) {
        this.ignored = ignored == null ? player -> false : ignored;
    }

    public ArmorAlertService(MyahConfig config, NotificationManager notifications, BiConsumer<String, String> party) {
        this.config = config;
        this.notifications = notifications;
        this.party = party;
    }

    public void tick(Minecraft minecraft, EquipmentGameCheck game) {
        updateGame(game);
        if (!game.isAllowed() || !config.armorAlerts.enabled || minecraft.theWorld == null || minecraft.thePlayer == null) return;
        for (EntityPlayer player : minecraft.theWorld.playerEntities) {
            if (player == minecraft.thePlayer || !player.isEntityAlive() || player.isSpectator() || ignored.test(player)) continue;
            EnumSet<Armor> discovered = EnumSet.noneOf(Armor.class);
            for (ItemStack stack : player.inventory.armorInventory) {
                if (stack == null) continue;
                ResourceLocation id = Item.itemRegistry.getNameForObject(stack.getItem());
                Armor armor = discover(player.getUniqueID(), id == null ? "" : id.toString());
                if (armor != null) discovered.add(armor);
            }
            if (!discovered.isEmpty()) {
                String material = discovered.size() == 2 ? "Iron and Diamond" : discovered.contains(Armor.IRON) ? "Iron" : "Diamond";
                String message = player.getName() + " has " + material + " Armor";
                notifications.show("ArmorAlerts", message, NotificationType.WARNING, "armor-" + player.getUniqueID() + discovered);
                MyahChat.info("ArmorAlerts | " + message);
                party.accept("ArmorAlerts", message);
            }
        }
    }

    void updateGame(EquipmentGameCheck game) {
        if (match != game.match()) { seen.clear(); match = game.match(); }
    }

    Armor discover(UUID player, String item) {
        if (!config.armorAlerts.enabled) return null;
        Armor armor = material(item);
        if (armor == null || armor == Armor.IRON && !config.armorAlerts.iron
            || armor == Armor.DIAMOND && !config.armorAlerts.diamond) return null;
        EnumSet<Armor> previous = seen.get(player);
        if (previous == null) { previous = EnumSet.noneOf(Armor.class); seen.put(player, previous); }
        return previous.add(armor) ? armor : null;
    }

    static Armor material(String item) {
        if (item == null) return null;
        for (String slot : new String[] {"helmet", "chestplate", "leggings", "boots"}) {
            if (("minecraft:iron_" + slot).equals(item)) return Armor.IRON;
            if (("minecraft:diamond_" + slot).equals(item)) return Armor.DIAMOND;
        }
        return null;
    }

    public void reset() { seen.clear(); match = Long.MIN_VALUE; }
}
