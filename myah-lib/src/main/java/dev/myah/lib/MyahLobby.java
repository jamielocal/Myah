package dev.myah.lib;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.LongSupplier;

/**
 * Keeps stats, tags and myah identities for the players around you, for any overlay or HUD.
 *
 * <p>Call {@link #update} a few times a second with who is listed, then read {@link #players} and
 * {@link #display}. Confine it to your game thread; lookups come back through the executor you give it.
 */
public final class MyahLobby {
    /** One listed player. */
    public static final class Entry {
        final UUID id;
        final String name;
        public Entry(UUID id, String name) {
            this.id = id;
            this.name = name == null ? "" : name;
        }
    }

    interface Service {
        boolean signedIn();
        CompletableFuture<PlayerStats> stats(UUID player);
        CompletableFuture<Map<String, MyahUser>> lookup(Collection<String> names);
        CompletableFuture<Map<String, List<Tag>>> urchin(Collection<String> names);
    }

    private static final long LOOKUP_INTERVAL_MS = 5000L;
    private static final long CACHE_MS = 10L * 60L * 1000L;
    private static final long RETRY_MS = 60000L;

    /** Fetch BedWars and general stats. */
    public boolean stats = true;
    /** Show other myah users (needs a signed-in account). */
    public boolean myahUsers = true;
    /** Add Urchin blacklist tags (needs a signed-in account; the service rate-limits these tightly). */
    public boolean urchin;
    /** Append "(username)" to myah users' names. */
    public boolean showUsernames = true;
    /** Above this many listed players (a hub lobby) no stats or Urchin tags are requested. */
    public int maxStatsPlayers = 32;

    private final Service service;
    private final Executor gameThread;
    private final LongSupplier clock;
    private final SelfIdentity self = new SelfIdentity();
    private final LocalTags localTags = new LocalTags();
    private final Map<UUID, Entry> listed = new LinkedHashMap<UUID, Entry>();
    private final Map<UUID, Cached<PlayerStats>> statsCache = new HashMap<UUID, Cached<PlayerStats>>();
    private final Map<String, Cached<List<Tag>>> urchinCache = new HashMap<String, Cached<List<Tag>>>();
    private final List<Runnable> listeners = new ArrayList<Runnable>();
    private Map<String, MyahUser> users = Collections.emptyMap();
    private String yourName;
    private long nextLookupAt;
    private int generation;

    /** @param gameThread runs a task on your game thread, e.g. {@code mc::addScheduledTask} */
    public MyahLobby(MyahClient client, Executor gameThread) {
        this(new Service() {
            @Override public boolean signedIn() { return client.isSignedIn(); }
            @Override public CompletableFuture<PlayerStats> stats(UUID player) { return client.playerStats(player); }
            @Override public CompletableFuture<Map<String, MyahUser>> lookup(Collection<String> names) { return client.lookup(names); }
            @Override public CompletableFuture<Map<String, List<Tag>>> urchin(Collection<String> names) { return client.urchinTags(names); }
        }, gameThread, System::currentTimeMillis);
    }

    MyahLobby(Service service, Executor gameThread, LongSupplier clock) {
        this.service = service;
        this.gameThread = gameThread;
        this.clock = clock;
    }

    /** Your nick hider, rank faker and star faker. */
    public SelfIdentity self() { return self; }
    public LocalTags localTags() { return localTags; }
    /** Other myah users currently listed, keyed by lower-case Minecraft name. */
    public Map<String, MyahUser> myahUsers() { return users; }

    /** Runs on the game thread whenever new data arrives. */
    public void onChange(Runnable listener) { listeners.add(listener); }

    public void update(String yourName, Collection<Entry> entries) {
        this.yourName = yourName;
        listed.clear();
        for (Entry entry : entries) if (entry.id != null && !entry.name.isEmpty()) listed.put(entry.id, entry);
        long now = clock.getAsLong();
        boolean small = listed.size() <= maxStatsPlayers;
        if (stats && small) for (UUID id : listed.keySet()) requestStats(id, now);
        if (urchin && small && service.signedIn()) requestUrchin(now);
        if (myahUsers && service.signedIn() && now >= nextLookupAt) requestUsers(now);
    }

    /** Call when you change server or world. Cached stats are kept. */
    public void clear() {
        listed.clear();
        users = Collections.emptyMap();
        nextLookupAt = 0L;
        generation++;
    }

    /** Applies your fakers and myah users' identities to chat, tab, sidebar or name tag text. */
    public String display(String text) {
        String result = self.apply(text, yourName);
        return myahUsers ? MyahFormat.apply(result, users, showUsernames) : result;
    }

    /** Listed players in listing order; sort with {@link Column#order}. */
    public List<PlayerView> players() {
        List<PlayerView> views = new ArrayList<PlayerView>(listed.size());
        for (UUID id : listed.keySet()) views.add(player(id));
        return views;
    }

    /** Null if this player is not currently listed. */
    public PlayerView player(UUID id) {
        Entry entry = listed.get(id);
        if (entry == null) return null;
        boolean you = entry.name.equalsIgnoreCase(yourName);
        MyahUser user = you || !myahUsers ? null : users.get(entry.name.toLowerCase(Locale.ROOT));
        Cached<PlayerStats> cached = statsCache.get(id);
        PlayerStats value = cached == null ? null : cached.value;
        PlayerView.State state;
        if (value != null) state = value.found ? PlayerView.State.READY : PlayerView.State.NICKED;
        else if (!stats || cached == null) state = PlayerView.State.SKIPPED;
        else state = cached.failed ? PlayerView.State.FAILED : PlayerView.State.LOADING;

        List<Tag> tags = new ArrayList<Tag>(localTags.get(id));
        if (value != null) tags.addAll(value.tags);
        Cached<List<Tag>> blacklist = urchinCache.get(entry.name.toLowerCase(Locale.ROOT));
        if (urchin && blacklist != null && blacklist.value != null) tags.addAll(blacklist.value);

        int fake = you ? self.stars() : user == null ? 0 : user.stars;
        int level = fake > 0 ? fake : state == PlayerView.State.READY ? value.bedwars.stars : -1;
        String shown = you ? self.apply(entry.name, yourName)
            : user == null ? entry.name : MyahFormat.apply(entry.name, user, showUsernames);
        return new PlayerView(id, entry.name, shown, you, user, state, value, Collections.unmodifiableList(tags), level);
    }

    private void requestStats(UUID id, long now) {
        Cached<PlayerStats> cached = statsCache.get(id);
        if (cached != null && now < cached.refreshAt) return;
        PlayerStats previous = cached == null ? null : cached.value;
        statsCache.put(id, new Cached<PlayerStats>(previous, now + RETRY_MS, false));
        service.stats(id).whenComplete((value, failure) -> gameThread.execute(() -> {
            statsCache.put(id, failure == null ? new Cached<PlayerStats>(value, clock.getAsLong() + CACHE_MS, false)
                : new Cached<PlayerStats>(previous, clock.getAsLong() + RETRY_MS, true));
            changed();
        }));
    }

    private void requestUrchin(long now) {
        List<String> names = new ArrayList<String>();
        for (Entry entry : listed.values()) {
            Cached<List<Tag>> cached = urchinCache.get(entry.name.toLowerCase(Locale.ROOT));
            if (cached == null || now >= cached.refreshAt) names.add(entry.name);
        }
        if (names.isEmpty()) return;
        for (String name : names) urchinCache.put(name.toLowerCase(Locale.ROOT), new Cached<List<Tag>>(null, now + RETRY_MS, false));
        service.urchin(names).whenComplete((found, failure) -> gameThread.execute(() -> {
            if (failure != null) return;
            for (String name : names) {
                String key = name.toLowerCase(Locale.ROOT);
                List<Tag> tags = found.get(key);
                urchinCache.put(key, new Cached<List<Tag>>(tags == null ? Collections.<Tag>emptyList() : tags,
                    clock.getAsLong() + CACHE_MS, false));
            }
            changed();
        }));
    }

    private void requestUsers(long now) {
        nextLookupAt = now + LOOKUP_INTERVAL_MS;
        List<String> names = new ArrayList<String>();
        for (Entry entry : listed.values()) if (!entry.name.equalsIgnoreCase(yourName)) names.add(entry.name);
        int requested = generation;
        service.lookup(names).whenComplete((found, failure) -> gameThread.execute(() -> {
            if (failure != null || requested != generation) return;
            users = found;
            changed();
        }));
    }

    private void changed() {
        for (Runnable listener : listeners) listener.run();
    }

    private static final class Cached<T> {
        final T value;
        final long refreshAt;
        final boolean failed;
        Cached(T value, long refreshAt, boolean failed) {
            this.value = value;
            this.refreshAt = refreshAt;
            this.failed = failed;
        }
    }
}
