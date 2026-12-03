package dev.myah.alert;

import dev.myah.bedwars.BedWarsGameState;
import dev.myah.config.MyahConfig;
import java.util.EnumSet;
import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

public final class EquipmentGameCheckTest {
    @Test public void gameStartChatAndSidebarBedsReconcileWithoutDoubleCounting() {
        EquipmentGameCheck game = new EquipmentGameCheck(); Object world = new Object();
        game.update(world, BedWarsGameState.PRE_GAME, true, false, 100L);
        game.onChat("Protect your bed and destroy the enemy beds.", 500L);
        game.update(world, BedWarsGameState.IN_GAME, true, false, 700L);
        assertEquals(500L, game.elapsedMillis(1000L));
        game.onChat("BED DESTRUCTION > Grey Bed was destroyed by Alex!", 1100L);
        game.observeBedStatus("\u00a77S Gray: \u00a7c✘");
        game.observeBedStatus("R Red: 2 YOU");
        game.observeBedStatus("B Blue: ✓");
        assertEquals(2, game.bedsBroken());
        game.onChat("Party > Alex: BED DESTRUCTION > Blue Bed was destroyed by Alex!", 1200L);
        assertEquals(2, game.bedsBroken());
        game.update(world, BedWarsGameState.IN_GAME, false, false, 1500L);
        game.update(world, BedWarsGameState.IN_GAME, true, false, 1600L);
        assertEquals(2, game.bedsBroken()); assertEquals(1500L, game.elapsedMillis(2000L));
        game.onChat("All beds have been destroyed!", 2001L);
        assertEquals(8, game.bedsBroken());
    }

    @Test public void matchProgressClearsOnNewQueueAndRejectsForcedStarts() {
        EquipmentGameCheck game = new EquipmentGameCheck(); Object world = new Object();
        game.update(world, BedWarsGameState.PRE_GAME, true, false, 100L);
        game.update(world, BedWarsGameState.IN_GAME, true, false, 200L);
        game.onChat("BED DESTRUCTION > Red Bed was destroyed by Alex!", 300L);
        game.update(world, BedWarsGameState.ENDED, true, false, 400L);
        game.update(world, BedWarsGameState.PRE_GAME, true, false, 500L);
        game.update(world, BedWarsGameState.IN_GAME, true, false, 600L);
        assertEquals(0, game.bedsBroken()); assertEquals(100L, game.elapsedMillis(700L));
        game.reset();
        game.update(world, BedWarsGameState.IN_GAME, true, true, 1000L);
        game.onChat("Protect your bed and destroy the enemy beds.", 1100L);
        assertEquals(-1L, game.elapsedMillis(1200L));
    }

    @Test public void onlyAllowsLiveBedWarsAndRejectsCountdownOtherGamesAndForcedDebugStates() {
        EquipmentGameCheck game = new EquipmentGameCheck();
        Object world = new Object();
        for (BedWarsGameState state : new BedWarsGameState[] {BedWarsGameState.UNKNOWN, BedWarsGameState.LOBBY,
                BedWarsGameState.PRE_GAME, BedWarsGameState.ENDED}) {
            game.update(world, state, true, false);
            assertFalse(game.isAllowed());
        }
        game.update(world, BedWarsGameState.IN_GAME, false, false);
        assertFalse(game.isAllowed());
        game.update(world, BedWarsGameState.IN_GAME, true, true);
        assertFalse(game.isAllowed());
        game.update(world, BedWarsGameState.IN_GAME, true, false);
        assertTrue(game.isAllowed());
        game.update(null, BedWarsGameState.IN_GAME, true, false);
        assertFalse(game.isAllowed());
        assertTrue(EquipmentGameCheck.bedWarsTitle("\u00a7eBED WARS"));
        assertFalse(EquipmentGameCheck.bedWarsTitle("SKYWARS"));
        assertFalse(EquipmentGameCheck.bedWarsTitle(null));
    }

    @Test public void duplicateProtectionSurvivesScoreboardGapsAndModuleTogglesUntilANewMatch() {
        MyahConfig config = new MyahConfig();
        ItemAlertService items = new ItemAlertService(config, null);
        ArmorAlertService armor = new ArmorAlertService(config, null, (category, text) -> { });
        EquipmentGameCheck game = new EquipmentGameCheck();
        Object world = new Object();
        UUID player = UUID.randomUUID();
        game.update(world, BedWarsGameState.IN_GAME, true, false);
        items.updateGame(game);
        armor.updateGame(game);
        assertFalse(items.discoveries(player, "minecraft:ender_pearl", false, false).isEmpty());
        assertNotNull(armor.discover(player, "minecraft:iron_boots"));
        long match = game.match();
        game.update(world, BedWarsGameState.IN_GAME, false, false);
        items.tick(null, game);
        armor.tick(null, game);
        game.update(world, BedWarsGameState.IN_GAME, true, false);
        config.itemAlerts.enabled = false;
        config.armorAlerts.enabled = false;
        items.tick(null, game);
        armor.tick(null, game);
        config.itemAlerts.enabled = true;
        config.armorAlerts.enabled = true;
        assertEquals(match, game.match());
        assertTrue(items.discoveries(player, "minecraft:ender_pearl", false, false).isEmpty());
        assertNull(armor.discover(player, "minecraft:iron_leggings"));
        game.update(world, BedWarsGameState.ENDED, true, false);
        game.update(world, BedWarsGameState.PRE_GAME, true, false);
        game.update(world, BedWarsGameState.IN_GAME, true, false);
        items.updateGame(game);
        armor.updateGame(game);
        assertTrue(game.match() > match);
        assertFalse(items.discoveries(player, "minecraft:ender_pearl", false, false).isEmpty());
        assertNotNull(armor.discover(player, "minecraft:iron_boots"));
    }

    @Test public void blockedTicksDoNotScanEquipmentOrConsumeDiscoveriesAndWorldChangesStartFresh() {
        ItemAlertService items = new ItemAlertService(new MyahConfig(), null);
        ArmorAlertService armor = new ArmorAlertService(new MyahConfig(), null, (category, text) -> { });
        EquipmentGameCheck game = new EquipmentGameCheck();
        game.update(new Object(), BedWarsGameState.PRE_GAME, true, false);
        items.tick(null, game);
        armor.tick(null, game);
        UUID player = UUID.randomUUID();
        assertEquals(EnumSet.of(ItemAlertService.Alert.FIREBALL), items.discoveries(player, "minecraft:fire_charge", false, false));
        assertNotNull(armor.discover(player, "minecraft:diamond_boots"));
        game.update(new Object(), BedWarsGameState.IN_GAME, true, false);
        items.updateGame(game);
        armor.updateGame(game);
        assertFalse(items.discoveries(player, "minecraft:fire_charge", false, false).isEmpty());
        assertNotNull(armor.discover(player, "minecraft:diamond_boots"));
    }
}
