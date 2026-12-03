package dev.myah.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

public final class PartyStatsServiceTest {
    @Test public void parsesHypixelPartyMembersAndSize() {
        assertEquals(3, PartyStatsService.partySize("Party Members (3)"));
        assertEquals(Arrays.asList("Leader", "Member"), PartyStatsService.partyMembers(
            "Party Members: [MVP+] Leader ●, [VIP] Member ●"));
    }

    /** myah rewrites party text to "[rank] Name (myah username)", so only the leading name is the account. */
    @Test public void parsesEveryBulletSeparatedMemberIncludingMyahRewrittenEntries() {
        assertEquals(Arrays.asList("Voiren_"), PartyStatsService.partyMembers("Party Leader: Voiren_ \u25CF"));
        assertEquals(Arrays.asList("WASABI_WASABI_", "kat2rainbows", "Raindots"), PartyStatsService.partyMembers(
            "Party Members: WASABI_WASABI_ \u25CF kat2rainbows \u25CF [VIP] Raindots (zzz) \u25CF "));
        assertEquals(Arrays.asList("Moderator", "Second"), PartyStatsService.partyMembers(
            "Party Moderators: [MVP++] Moderator \u25CF Second \u25CF"));
    }

    @Test public void recognizesTheNoPartyResponse() {
        assertTrue(PartyStatsService.notInParty("You are not currently in a party!"));
    }
}
