package dev.myah.alert;

import dev.myah.chat.MyahChat;
import dev.myah.config.MyahConfig;
import dev.myah.notification.NotificationManager;
import dev.myah.notification.NotificationType;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.item.ItemPotion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.client.resources.I18n;

/** Observes equipment already visible to the client; each discovery alerts once per BedWars match. */
public final class ItemAlertService {
    enum Alert {
        OBSIDIAN("is holding Obsidian"), IRON_SWORD("is holding an Iron Sword"),
        DIAMOND_SWORD("is holding a Diamond Sword"), PEARL("is holding an Ender Pearl"),
        POTION("is holding a Potion"), FIREBALL("is holding a Fireball"), SHARPNESS("has Sharpness (enchanted sword)");
        final String message;
        Alert(String message) { this.message = message; }
    }

    private final MyahConfig config;
    private final NotificationManager notifications;
    private final java.util.function.BiConsumer<String, String> party;
    private final EarlyItemRule early;
    private final Map<UUID, EnumSet<Alert>> seen = new HashMap<UUID, EnumSet<Alert>>();
    private final Map<UUID, Set<String>> seenPotions = new HashMap<UUID, Set<String>>();
    private long match = Long.MIN_VALUE;
    private java.util.function.Predicate<EntityPlayer> ignored = player -> false;

    /** Players matching this predicate (teammates while Teams is on) never raise alerts. */
    public void ignore(java.util.function.Predicate<EntityPlayer> ignored) {
        this.ignored = ignored == null ? player -> false : ignored;
    }

    public ItemAlertService(MyahConfig config, NotificationManager notifications) {
        this(config, notifications, (category, message) -> { });
    }

    public ItemAlertService(MyahConfig config, NotificationManager notifications,
                            java.util.function.BiConsumer<String, String> party) {
        this.config = config;
        this.notifications = notifications;
        this.party = party;
        this.early = new EarlyItemRule(config);
    }

    public void tick(Minecraft minecraft, EquipmentGameCheck game) {
        updateGame(game);
        if (!game.isAllowed() || !config.itemAlerts.enabled || minecraft.theWorld == null || minecraft.thePlayer == null) return;
        for (EntityPlayer player : minecraft.theWorld.playerEntities) {
            if (player == minecraft.thePlayer || !player.isEntityAlive() || player.isSpectator() || ignored.test(player)) continue;
            ItemStack held = player.getHeldItem();
            String potion = potionDescription(held);
            if (held == null) continue;
            net.minecraft.util.ResourceLocation name = Item.itemRegistry.getNameForObject(held.getItem());
            EnumSet<Alert> discovered = discoveries(player.getUniqueID(), name == null ? "" : name.toString(),
                held.getItem() instanceof ItemSword, held.isItemEnchanted(), potion);
            String earlyFlag = early.observe(player.getUniqueID(), name == null ? "" : name.toString(), held.stackSize,
                potion, game, EquipmentGameCheck.now());
            if (!discovered.isEmpty() || earlyFlag != null) {
                String message = !discovered.isEmpty() ? discoveryMessage(player.getName(), discovered, potion) : player.getName();
                if (earlyFlag != null) message += "; " + earlyFlag;
                notifications.show("ItemAlerts", message, NotificationType.WARNING,
                    "item-alert-" + player.getUniqueID() + "-" + name + "-" + discovered + "-" + potionIdentity(potion) + "-" + (earlyFlag != null));
                MyahChat.info("ItemAlerts | " + message);
                party.accept("ItemAlerts", message);
            }
        }
    }

    void updateGame(EquipmentGameCheck game) {
        early.updateGame(game);
        if (match != game.match()) { seen.clear(); seenPotions.clear(); match = game.match(); }
    }

    static String discoveryMessage(String name, EnumSet<Alert> alerts, String potion) {
        Alert first = alerts.iterator().next();
        String detail = first == Alert.POTION ? "is holding a " + potion : first.message;
        if (alerts.contains(Alert.SHARPNESS) && first != Alert.SHARPNESS) detail += " (enchanted / Sharpness)";
        return name + " " + detail;
    }

    static String potionIdentity(String description) {
        return (description == null ? "Potion" : description).replaceAll("\\s*\\(\\d+:\\d{2}\\)", "");
    }

    EnumSet<Alert> discoveries(UUID player, ItemStack stack) {
        if (stack == null) return EnumSet.noneOf(Alert.class);
        Item item = stack.getItem();
        net.minecraft.util.ResourceLocation name = Item.itemRegistry.getNameForObject(item);
        return discoveries(player, name == null ? "" : name.toString(), item instanceof ItemSword, stack.isItemEnchanted(), potionDescription(stack));
    }

    EnumSet<Alert> discoveries(UUID player, String item, boolean sword, boolean enchanted) {
        return discoveries(player, item, sword, enchanted, "Potion");
    }

    EnumSet<Alert> discoveries(UUID player, String item, boolean sword, boolean enchanted, String potion) {
        EnumSet<Alert> result = EnumSet.noneOf(Alert.class);
        if (!config.itemAlerts.enabled) return result;
        if (config.itemAlerts.obsidian && "minecraft:obsidian".equals(item)) result.add(Alert.OBSIDIAN);
        if (config.itemAlerts.swords && "minecraft:iron_sword".equals(item)) result.add(Alert.IRON_SWORD);
        if (config.itemAlerts.swords && "minecraft:diamond_sword".equals(item)) result.add(Alert.DIAMOND_SWORD);
        if (config.itemAlerts.pearls && "minecraft:ender_pearl".equals(item)) result.add(Alert.PEARL);
        if (config.itemAlerts.potions && "minecraft:potion".equals(item)) result.add(Alert.POTION);
        if (config.itemAlerts.fireballs && "minecraft:fire_charge".equals(item)) result.add(Alert.FIREBALL);
        if (config.itemAlerts.sharpness && sword && enchanted) result.add(Alert.SHARPNESS);
        EnumSet<Alert> previous = seen.get(player);
        if (previous == null) {
            previous = EnumSet.noneOf(Alert.class);
            seen.put(player, previous);
        }
        boolean newPotion = false;
        if (result.remove(Alert.POTION)) {
            Set<String> potions = seenPotions.get(player);
            if (potions == null) { potions = new HashSet<String>(); seenPotions.put(player, potions); }
            newPotion = potions.add(potionIdentity(potion));
        }
        result.removeAll(previous);
        previous.addAll(result);
        if (newPotion) result.add(Alert.POTION);
        return result;
    }

    static String potionDescription(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof ItemPotion)) return "Potion";
        List<PotionEffect> effects = ((ItemPotion) stack.getItem()).getEffects(stack);
        if (effects == null || effects.isEmpty()) {
            return net.minecraft.util.EnumChatFormatting.getTextWithoutFormattingCodes(stack.getDisplayName());
        }
        StringBuilder label = new StringBuilder(ItemPotion.isSplash(stack.getMetadata()) ? "Splash Potion of " : "Potion of ");
        for (PotionEffect effect : effects) {
            if (label.charAt(label.length() - 1) != ' ') label.append(", ");
            label.append(effectLabel(I18n.format(effect.getEffectName()), effect.getAmplifier(), effect.getDuration()));
        }
        return label.toString();
    }

    static String effectLabel(String name, int amplifier, int ticks) {
        String[] levels = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        String result = name;
        if (amplifier > 0) result += " " + (amplifier < levels.length ? levels[amplifier] : Integer.toString(amplifier + 1));
        if (ticks > 20) {
            int seconds = ticks / 20;
            result += " (" + seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60 + ")";
        }
        return result;
    }

    public void reset() { seen.clear(); seenPotions.clear(); early.reset(); match = Long.MIN_VALUE; }
}
