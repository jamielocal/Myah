package dev.myah.lib;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonParser;
import dev.myah.lib.features.SniperScore;
import dev.myah.lib.features.SplitDetector;
import java.util.Arrays;
import java.util.UUID;
import org.junit.Test;

public class LibraryTest {
    private static final String YOUTUBE = "§c[§fYOUTUBE§c] ";

    private static MyahUser user(String nick, String rank, int stars) {
        return new MyahUser("RealName", "jamie", nick, rank, stars, "", "");
    }

    @Test
    public void showsRankNickAndUsernameForSendersButOnlyTheNickForMentions() {
        MyahUser user = user("Ghost", "YOUTUBE", 0);
        assertEquals(YOUTUBE + "Ghost (jamie): hi", MyahFormat.apply("[MVP+] RealName: hi", user, true));
        assertEquals("Bob: hello Ghost", MyahFormat.apply("Bob: hello RealName", user, true));
        assertEquals(YOUTUBE + "Ghost: hi", MyahFormat.apply("RealName: hi", user, false));
        assertEquals("RealNameX joined", MyahFormat.apply("RealNameX joined", user, true));
    }

    @Test
    public void replacesStarsAndFormatsBadges() {
        assertEquals("§b[312✫] RealName (jamie)", MyahFormat.apply("[5✫] RealName", user("", "", 312), true));
        assertEquals("§f[100✫]", MyahFormat.star(100));
        assertEquals("§d[Owner§d] ", MyahFormat.rank("Owner"));
    }

    @Test
    public void selfIdentityChangesOnlyYourNameAndRank() {
        SelfIdentity self = new SelfIdentity();
        String line = "\u00a7b[MVP\u00a7c+\u00a7b] RealName: hi";
        assertEquals(line, self.apply(line, "RealName"));
        assertTrue(self.setNick("Ghost"));
        assertTrue(self.setRank("youtube"));
        assertEquals("YOUTUBE", self.rank());
        assertEquals(YOUTUBE + "Ghost: hi", self.apply(line, "RealName"));
        assertEquals("Bob: hello Ghost", self.apply("Bob: hello RealName", "RealName"));
        assertTrue(self.setRank("none"));
        assertEquals("\u00a77Ghost: hi", self.apply(line, "RealName"));
        assertEquals("[MVP+] Other: hi", self.apply("[MVP+] Other: hi", "RealName"));
        assertFalse(self.setNick("bad name"));
        assertFalse(self.setRank("x]y"));
        assertEquals("Ghost", self.nick());
        assertTrue(self.setNick("off"));
        assertTrue(self.setRank("off"));
        assertEquals(line, self.apply(line, "RealName"));
    }

    @Test
    public void partnerSessionsRenewBeforeTheyExpire() {
        assertEquals(43200L - 600L, PartnerSession.delay(43200L));
        assertEquals(300L, PartnerSession.delay(600L));
        assertEquals(60L, PartnerSession.delay(0L));
    }

    @Test
    public void everyClientMustNameItselfAndOfficialIsReserved() {
        try (MyahClient client = MyahClient.create("My Client")) {
            assertEquals("My Client", client.clientName());
        }
        for (String bad : new String[] {null, "", "official", "OFFICIAL", "<x>"}) {
            try {
                MyahClient.create(bad).close();
                org.junit.Assert.fail("accepted " + bad);
            } catch (IllegalArgumentException expected) {
                // rejected before any request is made
            }
        }
    }

    @Test
    public void parsesBedWarsStats() {
        BedWarsStats stats = BedWarsStats.from(new JsonParser().parse("{\"player\":{\"displayname\":\"a\",\"stats\":{\"Bedwars\":"
            + "{\"Experience\":39638,\"final_kills_bedwars\":10,\"final_deaths_bedwars\":4}}}}").getAsJsonObject());
        assertTrue(stats.found);
        assertEquals(10, stats.stars);
        assertEquals(2.5D, stats.fkdr(), 0D);
        assertEquals(-1, stats.winstreak);
        assertFalse(BedWarsStats.from(new JsonParser().parse("{\"player\":null}").getAsJsonObject()).found);
    }

    @Test
    public void untrustedProfileValuesAreDropped() {
        MyahUser user = MyahUser.from(new JsonParser().parse(
            "{\"minecraftName\":\"RealName\",\"username\":\"jamie\",\"displayName\":\"bad name\",\"rank\":\"x]y\",\"stars\":5000}").getAsJsonObject());
        assertEquals("", user.nick);
        assertEquals("", user.rank);
        assertEquals(0, user.stars);
    }

    @Test
    public void detectsSplitsAndSniperRushes() {
        SplitDetector split = new SplitDetector();
        split.addTeammates(Arrays.asList("Mate"));
        assertNull(split.onChat("Me died.", "Me", 0L));
        assertEquals("Mate", split.onChat("Mate fell into the void.", "Me", 2000L));

        SniperScore sniper = new SniperScore();
        UUID player = UUID.randomUUID();
        sniper.observe(player, "minecraft:chainmail_boots", 28000L);
        sniper.observe(player, "minecraft:stone_sword", 29000L);
        sniper.observe(player, "minecraft:shears", 40000L);
        assertEquals(7, sniper.rushScore(player));
        assertEquals("likely sniper", sniper.verdict(player, 1));
        assertEquals("possible sniper", sniper.verdict(player, 0));
        assertEquals("chain 0:28, stone sword 0:29, shears 0:40", sniper.summary(player));
        assertTrue(SniperScore.freshAccount(0D, 1D, .5D, 0));
        assertFalse(SniperScore.freshAccount(1D, 0D, .5D, 0));
    }
}
