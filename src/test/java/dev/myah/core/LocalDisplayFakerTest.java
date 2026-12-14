package dev.myah.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.myah.config.MyahConfig;
import org.junit.Test;

public final class LocalDisplayFakerTest {
    @Test public void acceptsClientsWithoutTheForgeDisplayNameCache() {
        org.junit.Assert.assertNull(LocalDisplayFaker.displayNameRefresh(Object.class));
    }

    @Test public void refreshesTheCacheWhenTheForgeMethodExists() throws Exception {
        ForgeNameCache player = new ForgeNameCache();
        LocalDisplayFaker.displayNameRefresh(ForgeNameCache.class).invoke(player);
        assertTrue(player.refreshed);
    }

    public static final class ForgeNameCache {
        boolean refreshed;
        public void refreshDisplayName() { refreshed = true; }
    }

    @Test public void addsFakeRankWhenNoRankWasPresent() {
        MyahConfig config = rankConfig("VIP");
        assertEquals(LocalDisplayFaker.rewrite("[VIP] Player", config, "Player", -1),
            LocalDisplayFaker.rewrite("Player", config, "Player", -1));
    }

    @Test public void replacesOnlyTheJoinedPlayersSupportedRank() {
        MyahConfig config = rankConfig("MVP++");
        String changed = LocalDisplayFaker.rewrite("[VIP] Wordscale", config, "Wordscale", -1);
        assertTrue(changed.contains("MVP"));
        assertTrue(changed.endsWith("Wordscale"));
        assertEquals("[VIP] SomeoneElse", LocalDisplayFaker.rewrite("[VIP] SomeoneElse", config, "Wordscale", -1));
    }

    @Test public void hidesTheJoinedNameAndLiquidProxyHost() {
        MyahConfig config = new MyahConfig();
        config.fakers.nickHide = true;
        config.fakers.fakeName = "Hidden";
        assertEquals("Hidden joined *****", LocalDisplayFaker.rewrite("Wordscale joined tunnel.liquidproxy.net", config, "Wordscale", -1));
    }

    @Test public void hidesLiquidProxyHostsWithoutNameHider() {
        assertEquals("Connected through *****", LocalDisplayFaker.rewrite("Connected through tunnel.liquidproxy.net", new MyahConfig(), "Wordscale", -1));
    }

    @Test public void rewritesFormattedUnrankedHypixelChat() {
        MyahConfig config = rankConfig("MVP+");
        config.fakers.nickHide = true;
        config.fakers.fakeName = "Hidden";
        String changed = LocalDisplayFaker.rewrite("\u00A7r\u00A77Wordscale\u00A7r\u00A77: hello", config, "Wordscale", -1);
        assertTrue(changed.contains("[MVP"));
        assertTrue(changed.contains("\u00A7b] Hidden"));
        assertFalse(changed.contains("Wordscale"));
    }

    @Test public void givesAnUnrankedNameTheFakeRankColour() {
        String changed = LocalDisplayFaker.rewrite("\u00A7r\u00A77Wordscale", rankConfig("VIP"), "Wordscale", -1);
        assertEquals("\u00A7a[VIP] Wordscale", changed);
    }

    @Test public void makesOnlyTheFakedPlayersGrayChatColorWhite() {
        assertEquals("\u00a7a[VIP] Wordscale\u00a7r\u00a7f: hello",
            LocalDisplayFaker.whiteGrayChatColor("\u00a7a[VIP] Wordscale\u00a7r\u00a77: hello", "Wordscale"));
        assertEquals("\u00a77SomeoneElse\u00a77: hello",
            LocalDisplayFaker.whiteGrayChatColor("\u00a77SomeoneElse\u00a77: hello", "Wordscale"));
    }

    @Test public void formatsStaffAsTheHypixelRank() {
        assertEquals("\u00A7c[\u00A7eዞ\u00A7c] Player", LocalDisplayFaker.rewrite("Player", rankConfig("STAFF"), "Player", -1));
    }

    @Test public void showsTheFakeIdentityInGeneralChatMessages() {
        MyahConfig config = rankConfig("MVP++");
        config.fakers.nickHide = true;
        config.fakers.fakeName = "Hidden";
        String changed = LocalDisplayFaker.rewrite("Wordscale was killed by Someone", config, "Wordscale", -1);
        assertTrue(changed.contains("MVP"));
        assertTrue(changed.contains("Hidden was killed"));
    }

    @Test public void replacesOnlyVerifiedOwnBedWarsStars() {
        MyahConfig config = new MyahConfig();
        config.fakers.starFaker = true;
        config.fakers.fakeStars = 450;
        String source = LocalDisplayFaker.formatStar(250) + " [VIP] Wordscale";
        assertTrue(LocalDisplayFaker.rewrite(source, config, "Wordscale", 250).contains("450"));
        assertEquals(source, LocalDisplayFaker.rewrite(source, config, "Wordscale", 251));
    }

    @Test public void formatsVerifiedPrestigeColours() {
        assertTrue(LocalDisplayFaker.formatStar(99).contains("[99"));
        assertTrue(LocalDisplayFaker.formatStar(100).contains("[100"));
        assertTrue(LocalDisplayFaker.formatStar(200).contains("[200"));
        assertTrue(LocalDisplayFaker.formatStar(999).contains("[999"));
        assertTrue(LocalDisplayFaker.formatStar(1000).length() > LocalDisplayFaker.formatStar(999).length());
        assertFalse(LocalDisplayFaker.formatStar(100).equals(LocalDisplayFaker.formatStar(200)));
    }

    @Test public void formatsCustomRanksInPurple() {
        MyahConfig config = rankConfig(MyahConfig.FAKE_RANK_CUSTOM);
        config.fakers.customRank = "MYAH-DEV";
        assertEquals("\u00A7d[MYAH-DEV\u00A7d] Player", LocalDisplayFaker.rewrite("Player", config, "Player", -1));
    }

    private static MyahConfig rankConfig(String rank) {
        MyahConfig config = new MyahConfig();
        config.fakers.rankFaker = true;
        config.fakers.fakeRank = rank;
        return config;
    }

    @Test
    public void pinsYoutubeStaffAndCustomRanksAboveServerTeams() {
        org.junit.Assert.assertTrue(LocalDisplayFaker.pinsToTop("YOUTUBE"));
        org.junit.Assert.assertTrue(LocalDisplayFaker.pinsToTop("STAFF"));
        org.junit.Assert.assertTrue(LocalDisplayFaker.pinsToTop(MyahConfig.FAKE_RANK_CUSTOM));
        org.junit.Assert.assertFalse(LocalDisplayFaker.pinsToTop("MVP++"));
        for (String serverTeam : new String[] {"!", "0000ADMIN", "a1YOUTUBE", "AMVP++", "zzNON", "#1"}) {
            org.junit.Assert.assertTrue(serverTeam, LocalDisplayFaker.TOP_TAB_TEAM.compareTo(serverTeam) < 0);
        }
    }

    @Test
    public void pinsOtherUsersPublishedYoutubeStaffAndCustomRanks() {
        assertTrue(LocalDisplayFaker.pinsRankToTop("YOUTUBE"));
        assertTrue(LocalDisplayFaker.pinsRankToTop("STAFF"));
        assertTrue(LocalDisplayFaker.pinsRankToTop("MyRank+"));
        assertFalse(LocalDisplayFaker.pinsRankToTop("MVP+"));
        assertFalse(LocalDisplayFaker.pinsRankToTop(""));
        assertFalse(LocalDisplayFaker.pinsRankToTop(null));
        // Our own pinned entry comes first, then pinned myah users, then every server team.
        assertTrue(LocalDisplayFaker.TOP_TAB_TEAM.compareTo(LocalDisplayFaker.REMOTE_TOP_TAB_TEAM + "aaa") < 0);
        assertTrue((LocalDisplayFaker.REMOTE_TOP_TAB_TEAM + "zzzzzzzzzzzzzzzz").compareTo("!") < 0);
    }

    @Test
    public void stripsOnlyRealRankBracketsFromLobbyTeamPrefixes() {
        assertEquals("", LocalDisplayFaker.stripRankPrefix("§b[MVP§c+§b] "));
        assertEquals("§7", LocalDisplayFaker.stripRankPrefix("§7"));
        assertEquals("§c§lR §c", LocalDisplayFaker.stripRankPrefix("§c§lR §c"));
        assertEquals("", LocalDisplayFaker.stripRankPrefix(null));
        assertTrue(LocalDisplayFaker.isLocalTeam(LocalDisplayFaker.REMOTE_TOP_TAB_TEAM + "jamie"));
        assertTrue(LocalDisplayFaker.isLocalTeam("A_MVP+" + LocalDisplayFaker.REMOTE_TEAM_SUFFIX + "jamie"));
        assertFalse(LocalDisplayFaker.isLocalTeam("A_MVP+"));
    }
}
