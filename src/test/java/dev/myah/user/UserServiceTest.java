package dev.myah.user;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import dev.myah.api.network.HttpResponse;
import java.net.UnknownHostException;
import java.util.Collections;
import java.util.concurrent.CompletionException;
import org.junit.Test;

public final class UserServiceTest {
    @Test public void looksUpVisiblePlayersWithoutABedWarsRoster() {
        assertEquals(java.util.Arrays.asList("Nearby", "TabPlayer", "RosterOnly"),
            UserService.presenceLookupNames(java.util.Arrays.asList("Nearby"),
                java.util.Arrays.asList("nearby", "TabPlayer"), java.util.Arrays.asList("RosterOnly", "bad/name")));
        assertEquals(java.util.Arrays.asList("Nearby"), UserService.presenceLookupNames(
            java.util.Arrays.asList("Nearby"), java.util.Collections.emptyList(), java.util.Collections.emptyList()));
    }

    @Test public void prioritizesRenderedPlayersWhenTheTabListIsLarge() {
        java.util.List<String> roster = new java.util.ArrayList<String>();
        for (int index = 0; index < 100; index++) {
            roster.add("Roster" + index);
        }
        java.util.List<String> names = UserService.presenceLookupNames(java.util.Arrays.asList("Nearby"),
            java.util.Collections.emptyList(), roster);
        assertEquals(80, names.size());
        assertEquals("Nearby", names.get(0));
    }

    @Test public void supportsPresenceInSingleplayerAndAnyConnectedWorld() {
        assertTrue(UserService.canUseWorldPresence(true, false, true));
        assertTrue(UserService.canUseWorldPresence(true, true, false));
        assertTrue(!UserService.canUseWorldPresence(false, true, true));
        assertTrue(!UserService.canUseWorldPresence(true, false, false));
    }

    @Test
    public void usesTheConfiguredSecureServiceAndValidatesCredentials() {
        assertEquals("wss://myah.novoline.lol/v1/socket", UserService.USER_SERVICE_URL);
        assertEquals("s3pPLMBiTxaQ9kYGzzhZRbK+xOo=", LocalUserSocket.expectedAccept("dGhlIHNhbXBsZSBub25jZQ=="));
        assertTrue(UserService.validUsername("myah_user"));
        assertTrue(UserService.validPassword("not-important"));
        assertEquals("Admin", UserService.role("Admin"));
        assertEquals("User", UserService.role("unexpected"));
        assertTrue(UserService.usableTabPlayer("RealPlayer", false, 42));
        assertTrue(UserService.usableTabPlayer("NearbyPlayer", true, 0));
        assertTrue(!UserService.usableTabPlayer("TabBot", false, 0));
        assertEquals("hypixel.net", UserService.normalizeServerAddress("node.liquidproxy.net:25565"));
        assertEquals("hypixel.net", UserService.normalizeServerAddress("mc.hypixel.net"));
        assertEquals("play.example:25565", UserService.normalizeServerAddress("play.example:25565"));
        assertEquals("User service rejected the request (HTTP 426)",
            UserService.error(new HttpResponse(426, "", Collections.emptyMap(), 0L)));
    }

    @Test
    public void parsesOnlyValidatedMyahPresenceProfiles() {
        UserService.PresenceProfile profile = UserService.visibleProfiles("{\"users\":[{\"minecraftName\":\"RealName\",\"displayName\":\"HiddenName\",\"rank\":\"MVP+\",\"stars\":100,\"cape\":\"2wxa6iqb\",\"wings\":true,\"wingColor\":\"aabbcc\",\"username\":\"myah_user\"}]}").get("realname");
        assertEquals("HiddenName", profile.displayName);
        assertEquals("MVP+", profile.rank);
        assertEquals("myah_user", profile.username);
        assertEquals(100, profile.stars);
        assertTrue(profile.wings);
        assertEquals("aabbcc", profile.wingColor);
        assertEquals("\u00a7f[100\u272b] [DOGS] \u00a7b[MVP\u00a7c+\u00a7b] HiddenName (myah_user): hi",
            UserService.replaceRemoteIdentity("[123\u272b] [DOGS] [VIP] RealName: hi", "RealName", profile));
        assertEquals("Mentioned \u00a7b[MVP\u00a7c+\u00a7b] HiddenName (myah_user) here",
            UserService.replaceRemoteIdentity("Mentioned RealName here", "RealName", profile));
        assertEquals("\u00a7b[MVP\u00a7c+\u00a7b] HiddenName: hi",
            UserService.replaceRemoteIdentity("RealName: hi", "RealName", profile, false));
        assertEquals("\u00a7b[MVP\u00a7c+\u00a7b] HiddenName (myah_user): hi",
            UserService.replaceRemoteIdentity("RealName: hi", "RealName", profile));
        assertEquals("2nd Killer - \u00a7b[MVP\u00a7c+\u00a7b] HiddenName (myah_user) - 4",
            UserService.replaceRemoteIdentity("2nd Killer - RealName - 4", "RealName", profile));
        assertEquals("\u00a7b[MVP\u00a7c+\u00a7b] HiddenName (myah_user): hi",
            UserService.replaceRemoteIdentity("\u00a7b[MVP\u00a7c+\u00a7b] HiddenName (myah_user): hi", "RealName", profile));
        UserService.PresenceProfile staff = UserService.visibleProfiles("{\"users\":[{\"minecraftName\":\"StaffName\",\"displayName\":\"StaffName\",\"rank\":\"STAFF\",\"stars\":0,\"username\":\"staff_user\"}]}").get("staffname");
        assertEquals("\u00a7c[\u00a7eዞ\u00a7c] StaffName (staff_user): hi",
            UserService.replaceRemoteIdentity("[ADMIN] StaffName: hi", "StaffName", staff));
        UserService.PresenceProfile custom = UserService.visibleProfiles("{\"users\":[{\"minecraftName\":\"CustomName\",\"displayName\":\"\",\"rank\":\"MYAH-DEV\",\"stars\":0,\"username\":\"myah_user\"}]}").get("customname");
        assertEquals("MYAH-DEV", custom.rank);
        UserService.FriendPresence friend = UserService.friendPresences("{\"friends\":[{\"username\":\"myah_friend\",\"minecraftName\":\"FriendMC\"}]}").get("myah_friend");
        assertEquals("FriendMC", friend.minecraftName);
    }

    @Test
    public void preservesIrcMessageContent() {
        UserService.IrcMessage message = UserService.parseIrcBatch("{\"messages\":[{\"id\":1,\"username\":\"myah_user\",\"message\":\"\\u00a7ahello\"}]}", 0L).messages.get(0);
        assertEquals(1, message.id);
        assertEquals("myah_user", message.username);
        assertEquals("\u00a7ahello", message.message);
        assertEquals(7L, UserService.parseIrcBatch("{\"latest\":7}", 0L).latest);
    }

    @Test
    public void recognizesAnUnavailableUserService() {
        assertTrue(UserService.unavailable(new CompletionException(new UnknownHostException("offline"))));
    }
    @Test public void preservesStableUidsAndOrdersLongMessageIds() {
        String body = "{\"latest\":2147483650,\"messages\":["
            + "{\"id\":2147483650,\"uid\":42,\"username\":\"myah_user\",\"message\":\"second\"},"
            + "{\"id\":2147483649,\"uid\":42,\"username\":\"myah_user\",\"message\":\"first\"},"
            + "{\"id\":2147483649,\"uid\":42,\"username\":\"myah_user\",\"message\":\"first\"}]}";
        UserService.IrcBatch batch = UserService.parseIrcBatch(body, 0L);
        assertTrue(batch.valid);
        assertEquals(2, batch.messages.size());
        assertEquals(2147483649L, batch.messages.get(0).id);
        assertEquals(42L, batch.messages.get(0).uid);
        assertEquals(2147483650L, batch.latest);
    }

    @Test public void skipsMalformedIrcEntriesWithoutLosingFollowingMessages() {
        String body = "{\"latest\":3,\"messages\":[{\"id\":1,\"username\":{},\"message\":\"bad\"},"
            + "{\"id\":3,\"uid\":7,\"username\":\"myah_user\",\"message\":\"hello\"}]}";
        assertEquals(1, UserService.parseIrcBatch(body, 0L).messages.size());
        assertEquals(7L, UserService.parseIrcBatch(body, 0L).messages.get(0).uid);
        assertTrue(!UserService.parseIrcBatch("broken", 0L).valid);
    }

    @Test
    public void acceptsOnlyHexVerificationChallenges() {
        org.junit.Assert.assertTrue(UserService.validServerId("0123456789abcdef0123456789abcdef"));
        org.junit.Assert.assertFalse(UserService.validServerId("short"));
        org.junit.Assert.assertFalse(UserService.validServerId("0123456789abcdef0123456789abcdeZ"));
        org.junit.Assert.assertFalse(UserService.validServerId(null));
    }

    @Test
    public void rotatesThroughLargeLobbiesSoEveryPlayerIsLookedUp() {
        java.util.List<String> names = new java.util.ArrayList<String>();
        for (int index = 0; index < 200; index++) names.add("Player" + index);
        java.util.Set<String> seen = new java.util.HashSet<String>();
        int cursor = 0;
        for (int page = 0; page < 3; page++) {
            java.util.List<String> batch = UserService.rotatingBatch(names, cursor, UserService.LOOKUP_BATCH);
            assertEquals(UserService.LOOKUP_BATCH, batch.size());
            seen.addAll(batch);
            cursor = (cursor + UserService.LOOKUP_BATCH) % names.size();
        }
        assertEquals(200, seen.size());
        assertEquals(java.util.Arrays.asList("A", "B"), UserService.rotatingBatch(java.util.Arrays.asList("A", "B"), 7, 80));
    }

    @Test
    public void keepsProfilesFromEarlierPagesAndDropsPlayersWhoLeft() {
        java.util.Map<String, UserService.PresenceProfile> first = UserService.visibleProfiles(
            "{\"users\":[{\"minecraftName\":\"Kept\",\"displayName\":\"\",\"rank\":\"YOUTUBE\",\"stars\":0,\"username\":\"kept_user\"},"
            + "{\"minecraftName\":\"Gone\",\"displayName\":\"\",\"rank\":\"\",\"stars\":0,\"username\":\"gone_user\"},"
            + "{\"minecraftName\":\"Stopped\",\"displayName\":\"\",\"rank\":\"\",\"stars\":0,\"username\":\"stopped_user\"}]}");
        java.util.Map<String, UserService.PresenceProfile> second = UserService.visibleProfiles(
            "{\"users\":[{\"minecraftName\":\"Fresh\",\"displayName\":\"Nick\",\"rank\":\"MVP+\",\"stars\":0,\"username\":\"fresh_user\"}]}");
        java.util.Map<String, UserService.PresenceProfile> merged = UserService.mergeProfiles(first,
            java.util.Arrays.asList("Fresh", "Stopped"), second,
            new java.util.HashSet<String>(java.util.Arrays.asList("kept", "fresh", "stopped")));
        assertEquals(new java.util.HashSet<String>(java.util.Arrays.asList("kept", "fresh")), merged.keySet());
        assertEquals("YOUTUBE", merged.get("kept").getRank());
    }

    @Test
    public void rewritesNamesThatFollowAColourCodeDirectly() {
        UserService.PresenceProfile hidden = UserService.visibleProfiles("{\"users\":[{\"minecraftName\":\"RealName\",\"displayName\":\"Ghost\",\"rank\":\"\",\"stars\":0,\"username\":\"jamie\"}]}").get("realname");
        assertEquals("\u00a77Ghost (jamie)", UserService.replaceRemoteIdentity("\u00a77RealName", "RealName", hidden));
        assertEquals("xRealName", UserService.replaceRemoteIdentity("xRealName", "RealName", hidden));
    }

    @Test
    public void showsFakedRankNickAndMyahUsernameOnSenderAndMentions() {
        UserService.PresenceProfile jamie = UserService.visibleProfiles(
            "{\"users\":[{\"minecraftName\":\"Jamie\",\"displayName\":\"\",\"rank\":\"YOUTUBE\",\"stars\":0,\"username\":\"jamie\"}]}").get("jamie");
        String youtube = "\u00a7c[\u00a7fYOUTUBE\u00a7c] ";
        assertEquals(youtube + "Jamie (jamie): hi Jamie",
            UserService.replaceRemoteIdentity("[MVP+] Jamie: hi Jamie", "Jamie", jamie));
        assertEquals("Friend > " + youtube + "Jamie (jamie) joined.",
            UserService.replaceRemoteIdentity("Friend > Jamie joined.", "Jamie", jamie));
        UserService.PresenceProfile nick = UserService.visibleProfiles("{\"users\":[{\"minecraftName\":\"notmynick\",\"displayName\":\"Jamie\",\"rank\":\"YOUTUBE\",\"stars\":0,\"username\":\"jamie\"}]}").get("notmynick");
        assertEquals("SomeoneElse: Hello Jamie", UserService.replaceRemoteIdentity("SomeoneElse: Hello notmynick", "notmynick", nick));
        assertEquals("Bob\u00a77:\u00a7f hey Jamie!", UserService.replaceRemoteIdentity("Bob\u00a77:\u00a7f hey notmynick!", "notmynick", nick));
        UserService.PresenceProfile hidden = UserService.visibleProfiles(
            "{\"users\":[{\"minecraftName\":\"Jamie\",\"displayName\":\"Ghost\",\"rank\":\"Owner\",\"stars\":0,\"username\":\"jamie\"}]}").get("jamie");
        assertEquals("\u00a7d[Owner\u00a7d] Ghost (jamie): yo", UserService.replaceRemoteIdentity("Jamie: yo", "Jamie", hidden));
        assertEquals("\u00a7d[Owner\u00a7d] Ghost: yo", UserService.replaceRemoteIdentity("Jamie: yo", "Jamie", hidden, false));
    }
}
