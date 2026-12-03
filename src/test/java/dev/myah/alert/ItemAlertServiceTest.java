package dev.myah.alert;

import dev.myah.config.MyahConfig;
import java.util.EnumSet;
import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ItemAlertServiceTest {
    @Test public void potionDurationChangesDoNotAlertAgainButDifferentEffectsAndLevelsDo() {
        ItemAlertService service = new ItemAlertService(new MyahConfig(), null);
        UUID player = UUID.randomUUID();
        assertFalse(service.discoveries(player, "minecraft:potion", false, false, "Potion of Speed II (0:45)").isEmpty());
        assertTrue(service.discoveries(player, "minecraft:potion", false, false, "Potion of Speed II (0:30)").isEmpty());
        assertTrue(service.discoveries(player, "minecraft:potion", false, false, "Potion of Speed II").isEmpty());
        assertFalse(service.discoveries(player, "minecraft:potion", false, false, "Potion of Speed III (0:30)").isEmpty());
        assertFalse(service.discoveries(player, "minecraft:potion", false, false, "Potion of Invisibility (0:30)").isEmpty());
    }

    @Test public void combinesFirstSwordAndEnchantmentDiscoveriesIntoOneMessage() {
        ItemAlertService service = new ItemAlertService(new MyahConfig(), null);
        UUID player = UUID.randomUUID();
        EnumSet<ItemAlertService.Alert> discovered = service.discoveries(player, "minecraft:iron_sword", true, true);
        assertEquals("Alex is holding an Iron Sword (enchanted / Sharpness)",
            ItemAlertService.discoveryMessage("Alex", discovered, "Potion"));
        assertTrue(service.discoveries(player, "minecraft:iron_sword", true, true).isEmpty());
        assertTrue(service.discoveries(player, "minecraft:iron_sword", true, false).isEmpty());
        assertTrue(service.discoveries(player, "minecraft:iron_sword", true, true).isEmpty());
    }
    @Test public void namesPotionEffectsAndReportsEachPotionTypeOnce() {
        assertEquals("Speed II (0:45)", ItemAlertService.effectLabel("Speed", 1, 900));
        assertEquals("Jump Boost V (1:00)", ItemAlertService.effectLabel("Jump Boost", 4, 1200));
        assertEquals("Invisibility (0:30)", ItemAlertService.effectLabel("Invisibility", 0, 600));
        assertEquals("Instant Health II", ItemAlertService.effectLabel("Instant Health", 1, 1));
        ItemAlertService service = new ItemAlertService(new MyahConfig(), null);
        UUID player = UUID.randomUUID();
        assertTrue(service.discoveries(player, "minecraft:potion", false, false, "Potion of Speed II (0:45)")
            .contains(ItemAlertService.Alert.POTION));
        assertTrue(service.discoveries(player, "minecraft:potion", false, false, "Potion of Speed II (0:45)").isEmpty());
        assertTrue(service.discoveries(player, "minecraft:potion", false, false, "Potion of Invisibility (0:30)")
            .contains(ItemAlertService.Alert.POTION));
        service.reset();
        assertTrue(service.discoveries(player, "minecraft:potion", false, false, "Potion of Speed II (0:45)")
            .contains(ItemAlertService.Alert.POTION));
    }

    @Test public void detectsFireballsAndRespectsTheirToggle() {
        MyahConfig config = new MyahConfig();
        ItemAlertService service = new ItemAlertService(config, null);
        UUID player = UUID.randomUUID();
        config.itemAlerts.fireballs = false;
        assertTrue(service.discoveries(player, "minecraft:fire_charge", false, false).isEmpty());
        config.itemAlerts.fireballs = true;
        assertEquals(EnumSet.of(ItemAlertService.Alert.FIREBALL), service.discoveries(player, "minecraft:fire_charge", false, false));
        assertTrue(service.discoveries(player, "minecraft:fire_charge", false, false).isEmpty());
    }

    @Test public void identifiesEveryRequestedItemAndIgnoresOtherItems() {
        ItemAlertService service = new ItemAlertService(new MyahConfig(), null);
        UUID player = UUID.randomUUID();
        assertEquals(EnumSet.of(ItemAlertService.Alert.OBSIDIAN), service.discoveries(player, "minecraft:obsidian", false, false));
        assertEquals(EnumSet.of(ItemAlertService.Alert.IRON_SWORD), service.discoveries(player, "minecraft:iron_sword", true, false));
        assertEquals(EnumSet.of(ItemAlertService.Alert.DIAMOND_SWORD), service.discoveries(player, "minecraft:diamond_sword", true, false));
        assertEquals(EnumSet.of(ItemAlertService.Alert.PEARL), service.discoveries(player, "minecraft:ender_pearl", false, false));
        assertEquals(EnumSet.of(ItemAlertService.Alert.POTION), service.discoveries(player, "minecraft:potion", false, false));
        assertTrue(service.discoveries(player, "minecraft:apple", false, false).isEmpty());
        assertTrue(service.discoveries(player, null).isEmpty());
    }

    @Test public void detectsNewSwordEnchantmentWithoutRepeatingItemAlerts() {
        ItemAlertService service = new ItemAlertService(new MyahConfig(), null);
        UUID player = UUID.randomUUID();
        service.discoveries(player, "minecraft:iron_sword", true, false);
        assertTrue(service.discoveries(player, "minecraft:iron_sword", true, false).isEmpty());
        assertEquals(EnumSet.of(ItemAlertService.Alert.SHARPNESS), service.discoveries(player, "minecraft:iron_sword", true, true));
        assertTrue(service.discoveries(player, null).isEmpty());
        assertTrue(service.discoveries(player, "minecraft:iron_sword", true, true).isEmpty());
        service.reset();
        assertEquals(EnumSet.of(ItemAlertService.Alert.IRON_SWORD, ItemAlertService.Alert.SHARPNESS),
            service.discoveries(player, "minecraft:iron_sword", true, true));
    }

    @Test public void respectsTogglesAndTracksPlayersSeparately() {
        MyahConfig config = new MyahConfig();
        ItemAlertService service = new ItemAlertService(config, null);
        UUID player = UUID.randomUUID();
        config.itemAlerts.enabled = false;
        assertTrue(service.discoveries(player, "minecraft:ender_pearl", false, false).isEmpty());
        config.itemAlerts.enabled = true;
        config.itemAlerts.pearls = false;
        assertTrue(service.discoveries(player, "minecraft:ender_pearl", false, false).isEmpty());
        config.itemAlerts.pearls = true;
        assertFalse(service.discoveries(player, "minecraft:ender_pearl", false, false).isEmpty());
        assertFalse(service.discoveries(UUID.randomUUID(), "minecraft:ender_pearl", false, false).isEmpty());
        assertTrue(service.discoveries(player, "minecraft:diamond_axe", false, true).isEmpty());
        assertEquals(EnumSet.of(ItemAlertService.Alert.SHARPNESS),
            service.discoveries(player, "minecraft:wooden_sword", true, true));
    }
}
