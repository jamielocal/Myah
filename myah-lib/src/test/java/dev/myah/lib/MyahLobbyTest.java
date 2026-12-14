package dev.myah.lib;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.Test;

public class MyahLobbyTest {
    private static final UUID ME = new UUID(0x4000L, 1L), ENEMY = new UUID(0x4000L, 2L), NICK = new UUID(0x1000L, 3L);

    private static PlayerStats stats(String json) { return PlayerStats.from(new JsonParser().parse(json.replace('\'', '"')).getAsJsonObject()); }

    private final List<UUID> requested = new ArrayList<UUID>();
    private long now = 1000L;
    private final MyahLobby lobby = new MyahLobby(new MyahLobby.Service() {
        @Override public boolean signedIn() { return true; }
        @Override public CompletableFuture<PlayerStats> stats(UUID player) {
            requested.add(player);
            return CompletableFuture.completedFuture(MyahLobbyTest.stats(NICK.equals(player) ? "{'player':null}"
                : "{'player':{'displayname':'x','newPackageRank':'MVP_PLUS','networkExp':0,'stats':{'Bedwars':"
                + "{'Experience':39638,'final_kills_bedwars':" + (ENEMY.equals(player) ? 90 : 10) + ",'final_deaths_bedwars':10},"
                + "'Duels':{'wins':6,'losses':3}}},'myahTags':[{'tag':'Community','reason':'reviewed'}]}"));
        }
        @Override public CompletableFuture<Map<String, MyahUser>> lookup(Collection<String> names) {
            Map<String, MyahUser> users = new HashMap<String, MyahUser>();
            users.put("enemy", new MyahUser("Enemy", "their_name", "Ghost", "YOUTUBE", 500, "", ""));
            return CompletableFuture.completedFuture(users);
        }
        @Override public CompletableFuture<Map<String, List<Tag>>> urchin(Collection<String> names) {
            return CompletableFuture.completedFuture(Collections.singletonMap("enemy",
                Collections.singletonList(new Tag("urchin", "Sniper", "reported"))));
        }
    }, Runnable::run, () -> now);

    private static List<MyahLobby.Entry> everyone() {
        return Arrays.asList(new MyahLobby.Entry(ME, "Me"), new MyahLobby.Entry(ENEMY, "Enemy"), new MyahLobby.Entry(NICK, "Hidden1"));
    }

    @Test
    public void givesOverlayDataWithFakersMyahUsersStatsAndTags() {
        lobby.urchin = true;
        lobby.self().setNick("Fake");
        lobby.self().setStars(900);
        lobby.localTags().add(ENEMY, "Rusher", "mine");
        lobby.update("Me", everyone());

        PlayerView me = lobby.player(ME);
        assertTrue(me.you);
        assertEquals("Fake", me.displayName);
        assertEquals(900, me.stars);

        PlayerView enemy = lobby.player(ENEMY);
        assertEquals("their_name", enemy.myahUsername());
        assertTrue(enemy.displayName.endsWith("Ghost (their_name)"));
        assertEquals(500, enemy.stars);
        assertEquals("9.00", Column.FKDR.text(enemy));
        assertEquals("Rusher, Community, Sniper", Column.TAGS.text(enemy));
        assertEquals("MVP+", enemy.stats.rank);
        assertEquals(1D, enemy.stats.networkLevel, 0D);
        assertEquals(2D, enemy.stats.duels.wlr(), 0D);
        assertEquals(90D, enemy.stats.value("Bedwars", "final_kills_bedwars"), 0D);

        PlayerView nicked = lobby.player(NICK);
        assertEquals(PlayerView.State.NICKED, nicked.state);
        assertEquals("NICK", Column.TAGS.text(nicked));
        assertEquals("-", Column.FKDR.text(nicked));

        List<PlayerView> sorted = lobby.players();
        sorted.sort(Column.FKDR.order());
        assertEquals("Enemy", sorted.get(0).name);
        assertTrue(lobby.display("[5✫] Me: hi").contains("[900✫]"));
    }

    @Test
    public void cachesStatsAndSkipsThemInBusyLobbies() {
        lobby.update("Me", everyone());
        now += 1000L;
        lobby.update("Me", everyone());
        assertEquals(3, requested.size());
        requested.clear();
        lobby.maxStatsPlayers = 2;
        UUID fresh = UUID.randomUUID();
        List<MyahLobby.Entry> crowd = new ArrayList<MyahLobby.Entry>(everyone());
        crowd.add(new MyahLobby.Entry(fresh, "New"));
        lobby.update("Me", crowd);
        assertTrue(requested.isEmpty());
        assertEquals(PlayerView.State.SKIPPED, lobby.player(fresh).state);
    }

    @Test
    public void localTagsSurviveSavingAndLoading() {
        LocalTags tags = new LocalTags();
        tags.add(ENEMY, "Cheater", "§cseen\nit");
        LocalTags loaded = new LocalTags();
        loaded.load(tags.toJson());
        assertEquals("Cheater", loaded.get(ENEMY).get(0).label);
        assertEquals("seen it", loaded.get(ENEMY).get(0).reason);
        loaded.load("garbage");
        assertTrue(loaded.get(ENEMY).isEmpty());
    }
}
