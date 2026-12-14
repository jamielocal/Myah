package dev.myah.alert;

import dev.myah.config.MyahConfig;
import org.junit.Test;
import static org.junit.Assert.*;

public final class AlertPartyNotifierTest {
    @Test public void enabledEquipmentAlertEnqueuesAPartyCommandInsteadOfLocalChat() {
        dev.myah.chat.LocalChatQueue.clear();
        try {
            MyahConfig config = new MyahConfig();
            config.automation.partyNotifier = true;
            AlertPartyNotifier notifier = new AlertPartyNotifier(config);
            Object world = new Object();
            EquipmentGameCheck game = new EquipmentGameCheck();
            game.update(world, dev.myah.bedwars.BedWarsGameState.IN_GAME, true, false);
            notifier.tick(world, true, game);
            notifier.enqueue("ItemAlerts", "Alex has a Pearl");
            notifier.tick(world, true, game);
            assertEquals(1, dev.myah.chat.LocalChatQueue.size());
            // The outgoing queue deduplicates identical commands, proving the exact queued text.
            dev.myah.chat.LocalChatQueue.send("/pc [Myah] : Alex has a Pearl");
            assertEquals(1, dev.myah.chat.LocalChatQueue.size());
        } finally { dev.myah.chat.LocalChatQueue.clear(); }
    }

    @Test public void leavingAMatchDropsEquipmentAlertsBeforeTheyReachChat() {
        dev.myah.chat.LocalChatQueue.clear();
        try {
            MyahConfig config = new MyahConfig();
            config.automation.partyNotifier = true;
            AlertPartyNotifier notifier = new AlertPartyNotifier(config);
            Object world = new Object();
            EquipmentGameCheck game = new EquipmentGameCheck();
            game.update(world, dev.myah.bedwars.BedWarsGameState.IN_GAME, true, false);
            notifier.tick(world, true, game);
            notifier.enqueue("ItemAlerts", "Alex has a Pearl");
            game.update(world, dev.myah.bedwars.BedWarsGameState.PRE_GAME, true, false);
            notifier.tick(world, true, game);
            assertEquals(0, dev.myah.chat.LocalChatQueue.size());
        } finally { dev.myah.chat.LocalChatQueue.clear(); }
    }

    @Test public void oldEquipmentPartySwitchesAreIgnoredAndEnabledModulesShareAutomatically() {
        MyahConfig config = new com.google.gson.Gson().fromJson("{\"automation\":{\"partyNotifier\":true,\"partyOnItemAlerts\":false,\"partyOnArmorAlerts\":false}}", MyahConfig.class);
        config.migrate();
        AlertPartyNotifier notifier = new AlertPartyNotifier(config);
        assertTrue(notifier.enabled("ItemAlerts")); assertTrue(notifier.enabled("ArmorAlerts"));
        assertFalse(new com.google.gson.Gson().toJson(config).contains("partyOnItemAlerts"));
        assertFalse(new com.google.gson.Gson().toJson(config).contains("partyOnArmorAlerts"));
        config.itemAlerts.enabled = false; assertFalse(notifier.enabled("ItemAlerts"));
        config.automation.partyOnAnticheat = false; assertFalse(notifier.enabled("AntiCheat"));
    }

    @Test public void everyNotifierCategoryUsesTheSamePartyChatCommand() {
        for (String category : new String[]{"ItemAlerts", "ArmorAlerts", "AntiCheat", "Trap", "Bed timer", "Stats"}) {
            assertEquals("/pc [Myah] : Message", AlertPartyNotifier.command(category, "Message"));
        }
        assertTrue(dev.myah.chat.PartyMessage.local("Bed Gone! in 3m").endsWith("Bed Gone! in 3m"));
    }

    @Test public void partyAnnouncementsStripFormattingAndControlCharacters() {
        for (String category : new String[]{"ItemAlerts", "ArmorAlerts", "AntiCheat", "Trap", "Bed timer", "Stats"}) {
            assertEquals("/pc [Myah] : Message /other",
                AlertPartyNotifier.command(category, "\u00a7cMessage\n/other"));
        }
    }

    @Test public void requiresMasterSwitchAndRespectsCategorySwitches() {
        MyahConfig config = new MyahConfig();
        AlertPartyNotifier party = new AlertPartyNotifier(config);
        assertFalse(party.enabled("ItemAlerts"));
        config.automation.partyNotifier = true;
        assertTrue(party.enabled("ItemAlerts"));
        assertTrue(party.enabled("ArmorAlerts"));
        assertTrue(party.enabled("AntiCheat"));
        config.armorAlerts.enabled = false;
        assertFalse(party.enabled("ArmorAlerts"));
        config.itemAlerts.enabled = false;
        assertFalse(party.enabled("ItemAlerts"));
        config.detection.anticheat = false;
        assertFalse(party.enabled("AntiCheat"));
        assertFalse(party.enabled("Unknown"));
    }

    @Test public void sendsPlainPartyTextWithinTheVanillaLimit() {
        assertEquals("/pc [Myah] : Alex has a Pearl", dev.myah.chat.PartyMessage.command("\u00a7cAlex\u00a7r has a Pearl"));
        String longText = String.join("", java.util.Collections.nCopies(150, "x"));
        String command = dev.myah.chat.PartyMessage.command(longText + "\n/other");
        assertEquals(100, command.length());
        assertTrue(command.endsWith("..."));
        assertFalse(command.contains("\n"));
    }
}
