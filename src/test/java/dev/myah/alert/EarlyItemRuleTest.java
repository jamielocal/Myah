package dev.myah.alert;

import dev.myah.bedwars.BedWarsGameState;
import dev.myah.config.MyahConfig;
import java.util.Arrays;
import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

public final class EarlyItemRuleTest {
    @Test public void timeRuleRequiresSelectedTypeAndMinimumVisibleStackWithinWindow() {
        MyahConfig config = settings(); config.itemAlerts.earlyRule = "Time"; config.itemAlerts.earlyMinimumCount = 4;
        EquipmentGameCheck game = started(1000L); EarlyItemRule rule = new EarlyItemRule(config); UUID player = UUID.randomUUID();
        assertNull(rule.observe(player, "minecraft:obsidian", 3, "", game, 2000L));
        assertNull(rule.observe(player, "minecraft:fire_charge", 4, "", game, 2000L));
        assertNotNull(rule.observe(player, "minecraft:obsidian", 4, "", game, 121000L));
        assertNull(rule.observe(UUID.randomUUID(), "minecraft:obsidian", 4, "", game, 121001L));
    }

    @Test public void bedRuleUsesGlobalDistinctBedsAndStrictBeforeBoundary() {
        MyahConfig config = settings(); config.itemAlerts.earlyRule = "Beds";
        EquipmentGameCheck game = started(1000L); EarlyItemRule rule = new EarlyItemRule(config);
        game.onChat("BED DESTRUCTION > Red Bed was destroyed by Alex!", 2000L);
        game.onChat("BED DESTRUCTION > Red Bed was destroyed by Alex!", 2001L);
        assertEquals(1, game.bedsBroken());
        assertNotNull(rule.observe(UUID.randomUUID(), "minecraft:obsidian", 1, "", game, 999000L));
        game.onChat("BED DESTRUCTION > Blue Bed was destroyed by Steve!", 3000L);
        assertEquals(2, game.bedsBroken());
        assertNull(rule.observe(UUID.randomUUID(), "minecraft:obsidian", 1, "", game, 4000L));
    }

    @Test public void eitherAndBothApplyTheConfiguredCombination() {
        MyahConfig config = settings(); EquipmentGameCheck game = started(1000L); EarlyItemRule rule = new EarlyItemRule(config);
        config.itemAlerts.earlyRule = "Both";
        assertNull(rule.observe(UUID.randomUUID(), "minecraft:obsidian", 1, "", game, 200000L));
        config.itemAlerts.earlyRule = "Either";
        assertNotNull(rule.observe(UUID.randomUUID(), "minecraft:obsidian", 1, "", game, 200000L));
        game.onChat("BED DESTRUCTION > Red Bed was destroyed by Alex!", 2000L);
        game.onChat("BED DESTRUCTION > Blue Bed was destroyed by Alex!", 3000L);
        assertNotNull(rule.observe(UUID.randomUUID(), "minecraft:obsidian", 1, "", game, 4000L));
        config.itemAlerts.earlyRule = "Both";
        assertNull(rule.observe(UUID.randomUUID(), "minecraft:obsidian", 1, "", game, 4000L));
    }

    @Test public void deduplicatesPerPlayerItemAndMatchAcrossStackChangesAndModuleToggles() {
        MyahConfig config = settings(); EquipmentGameCheck game = started(1000L); EarlyItemRule rule = new EarlyItemRule(config);
        UUID player = UUID.randomUUID();
        assertNotNull(rule.observe(player, "minecraft:obsidian", 1, "", game, 2000L));
        config.itemAlerts.earlyFlags = false;
        assertNull(rule.observe(player, "minecraft:obsidian", 4, "", game, 2100L));
        config.itemAlerts.earlyFlags = true;
        assertNull(rule.observe(player, "minecraft:obsidian", 64, "", game, 2200L));
        Object world = new Object();
        game.update(world, BedWarsGameState.PRE_GAME, true, false, 3000L);
        game.update(world, BedWarsGameState.IN_GAME, true, false, 4000L);
        assertNotNull(rule.observe(player, "minecraft:obsidian", 1, "", game, 5000L));
    }

    @Test public void moduleOffAndNonBedWarsStatesDoNotConsumeFlags() {
        MyahConfig config = settings(); EquipmentGameCheck game = started(1000L); EarlyItemRule rule = new EarlyItemRule(config);
        UUID player = UUID.randomUUID(); config.itemAlerts.enabled = false;
        assertNull(rule.observe(player, "minecraft:obsidian", 1, "", game, 2000L));
        config.itemAlerts.enabled = true;
        assertNotNull(rule.observe(player, "minecraft:obsidian", 1, "", game, 2100L));
        game.reset();
        assertNull(rule.observe(UUID.randomUUID(), "minecraft:obsidian", 1, "", game, 2200L));
    }

    @Test public void joiningMidGameDoesNotInventAnEarlyStartOrZeroBrokenBeds() {
        EquipmentGameCheck game = new EquipmentGameCheck();
        game.update(new Object(), BedWarsGameState.IN_GAME, true, false, 1000L);
        assertEquals(-1L, game.elapsedMillis(1100L)); assertEquals(-1, game.bedsBroken());
        EarlyItemRule rule = new EarlyItemRule(settings());
        assertNull(rule.observe(UUID.randomUUID(), "minecraft:obsidian", 1, "", game, 1100L));
    }

    @Test public void potionDurationChangesDoNotRepeatEarlyFlagsButDistinctEffectsDo() {
        MyahConfig config = settings(); config.itemAlerts.earlyItems = Arrays.asList("Potion");
        EquipmentGameCheck game = started(0L); EarlyItemRule rule = new EarlyItemRule(config); UUID player = UUID.randomUUID();
        assertNotNull(rule.observe(player, "minecraft:potion", 1, "Potion of Speed II (0:45)", game, 1000L));
        assertNull(rule.observe(player, "minecraft:potion", 1, "Potion of Speed II (0:44)", game, 1001L));
        assertNotNull(rule.observe(player, "minecraft:potion", 1, "Potion of Invisibility (0:30)", game, 1002L));
    }

    private static MyahConfig settings() {
        MyahConfig config = new MyahConfig(); config.itemAlerts.earlyFlags = true;
        config.itemAlerts.earlyItems = Arrays.asList("Obsidian"); return config;
    }
    private static EquipmentGameCheck started(long now) {
        EquipmentGameCheck game = new EquipmentGameCheck(); Object world = new Object();
        game.update(world, BedWarsGameState.PRE_GAME, true, false, now - 1000L);
        game.update(world, BedWarsGameState.IN_GAME, true, false, now); return game;
    }
}
