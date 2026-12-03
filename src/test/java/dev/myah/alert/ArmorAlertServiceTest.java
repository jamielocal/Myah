package dev.myah.alert;

import dev.myah.config.MyahConfig;
import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ArmorAlertServiceTest {
    @Test public void announcesEachMaterialOnlyOncePerPlayerAndResetsForNewWorlds() {
        MyahConfig config = new MyahConfig();
        ArmorAlertService alerts = new ArmorAlertService(config, null, (category, message) -> { });
        UUID player = UUID.randomUUID();
        assertEquals(ArmorAlertService.Armor.IRON, alerts.discover(player, "minecraft:iron_boots"));
        assertNull(alerts.discover(player, "minecraft:iron_leggings"));
        assertEquals(ArmorAlertService.Armor.DIAMOND, alerts.discover(player, "minecraft:diamond_leggings"));
        assertEquals(ArmorAlertService.Armor.IRON, alerts.discover(UUID.randomUUID(), "minecraft:iron_boots"));
        alerts.reset();
        assertEquals(ArmorAlertService.Armor.IRON, alerts.discover(player, "minecraft:iron_chestplate"));
    }

    @Test public void respectsMaterialAndMasterTogglesWithoutConsumingDiscoveries() {
        MyahConfig config = new MyahConfig();
        ArmorAlertService alerts = new ArmorAlertService(config, null, (category, message) -> { });
        UUID player = UUID.randomUUID();
        config.armorAlerts.enabled = false;
        assertNull(alerts.discover(player, "minecraft:iron_boots"));
        config.armorAlerts.enabled = true;
        config.armorAlerts.iron = false;
        assertNull(alerts.discover(player, "minecraft:iron_boots"));
        config.armorAlerts.iron = true;
        assertEquals(ArmorAlertService.Armor.IRON, alerts.discover(player, "minecraft:iron_boots"));
        config.armorAlerts.diamond = false;
        assertNull(alerts.discover(player, "minecraft:diamond_boots"));
    }

    @Test public void recognizesOnlyIronAndDiamondArmor() {
        assertEquals(ArmorAlertService.Armor.DIAMOND, ArmorAlertService.material("minecraft:diamond_helmet"));
        assertNull(ArmorAlertService.material("minecraft:iron_sword"));
        assertNull(ArmorAlertService.material("minecraft:leather_boots"));
        assertNull(ArmorAlertService.material("custom:diamond_boots"));
    }
}
