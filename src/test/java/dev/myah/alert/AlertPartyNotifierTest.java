package dev.myah.alert;

import dev.myah.config.MyahConfig;
import org.junit.Test;
import static org.junit.Assert.*;

public final class AlertPartyNotifierTest {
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

    @Test public void everyNotifierCategoryUsesTheSameMyahPrefixLocally() {
        for (String category : new String[]{"ItemAlerts", "ArmorAlerts", "AntiCheat", "Trap", "Bed timer", "Stats"}) {
            String text = AlertPartyNotifier.local(category, "Message");
            assertTrue(text.endsWith("Message"));
            assertTrue(text.contains("Myah"));
        }
        assertTrue(dev.myah.chat.PartyMessage.local("Bed Gone! in 3m").endsWith("Bed Gone! in 3m"));
    }

    @Test public void notificationsNeverBecomeAChatPacket() {
        // The regression this guards: alerts were formatted as "/pc ..." and pushed through
        // LocalChatQueue.send, which calls sendChatMessage and so reached the server.
        for (String category : new String[]{"ItemAlerts", "ArmorAlerts", "AntiCheat", "Trap", "Bed timer", "Stats"}) {
            String text = AlertPartyNotifier.local(category, "Message");
            assertFalse("alert must not be a command: " + text, text.startsWith("/"));
            assertFalse("alert must not be party chat: " + text, text.contains("/pc "));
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
