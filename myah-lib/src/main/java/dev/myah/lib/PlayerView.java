package dev.myah.lib;

import java.util.List;
import java.util.UUID;

/** Everything known about one player right now: the raw material for any overlay. */
public final class PlayerView {
    public enum State {
        /** Stats requested, not back yet. */
        LOADING,
        READY,
        /** No Hypixel profile: almost always a nick. */
        NICKED,
        /** The lookup failed; it is retried after a minute. */
        FAILED,
        /** Stats are off, or too many players are listed (a lobby). */
        SKIPPED
    }

    public final UUID id;
    /** The real Minecraft name. */
    public final String name;
    /** Formatted name with fakers or the myah identity applied. */
    public final String displayName;
    public final boolean you;
    /** Null unless this is another myah user. */
    public final MyahUser myahUser;
    public final State state;
    /** Null unless {@code state == READY} or {@code NICKED}. */
    public final PlayerStats stats;
    /** Your local tags, reviewed myah tags and Urchin tags. */
    public final List<Tag> tags;
    /** The faked level for you or a myah user, otherwise the real one; -1 if unknown. */
    public final int stars;

    PlayerView(UUID id, String name, String displayName, boolean you, MyahUser myahUser, State state, PlayerStats stats,
               List<Tag> tags, int stars) {
        this.id = id;
        this.name = name;
        this.displayName = displayName;
        this.you = you;
        this.myahUser = myahUser;
        this.state = state;
        this.stats = stats;
        this.tags = tags;
        this.stars = stars;
    }

    /** "" unless this is another myah user. */
    public String myahUsername() { return myahUser == null ? "" : myahUser.username; }
}
