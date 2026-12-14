package dev.myah.lib;

import java.util.Locale;

/**
 * Your own nick hider, rank faker and star faker. {@link #apply} changes what you see; {@link #applyTo} shares it with
 * other myah users through your presence.
 */
public final class SelfIdentity {
    /** The rank value meaning "show no rank". Only your own screen can hide it. */
    public static final String HIDDEN = "none";
    private static final String[] RANKS = {"VIP", "VIP+", "MVP", "MVP+", "MVP++", "YOUTUBE", "STAFF"};

    private String nick = "";
    private String rank = "";
    private int stars;

    /** The fake BedWars level, or 0. */
    public int stars() { return stars; }

    /** 1-1000, or 0 to show the real level. False if out of range. */
    public boolean setStars(int value) {
        if (value < 0 || value > 1000) return false;
        stars = value;
        return true;
    }

    /** A number, or "off" (or empty). */
    public boolean setStars(String value) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty() || "off".equalsIgnoreCase(text)) return setStars(0);
        return text.matches("[0-9]{1,4}") && setStars(Integer.parseInt(text));
    }

    public String nick() { return nick; }
    /** "", {@link #HIDDEN}, a standard rank, or a custom one. */
    public String rank() { return rank; }

    /** A fake name, or "off" (or empty) to use your own. Returns false and changes nothing if invalid. */
    public boolean setNick(String value) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty() || "off".equalsIgnoreCase(text)) nick = "";
        else if (text.matches("[A-Za-z0-9_]{1,16}")) nick = text;
        else return false;
        return true;
    }

    /** A rank to show, "none" to hide your rank, or "off" to leave it alone. False if invalid. */
    public boolean setRank(String value) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty() || "off".equalsIgnoreCase(text)) rank = "";
        else if (HIDDEN.equalsIgnoreCase(text) || "hide".equalsIgnoreCase(text)) rank = HIDDEN;
        else if (text.matches("[A-Za-z0-9+_-]{1,16}")) rank = standard(text);
        else return false;
        return true;
    }

    /** Rewrites your name, rank and star badge in chat, tab, or name tag text. */
    public String apply(String text, String yourName) {
        if (text == null || yourName == null || nick.isEmpty() && rank.isEmpty() && stars == 0) return text;
        boolean hidden = HIDDEN.equals(rank);
        String result = hidden ? MyahFormat.hideRank(text, yourName) : text;
        return MyahFormat.apply(result, new MyahUser(yourName, "", nick, hidden ? "" : rank, stars, "", ""), false);
    }

    /** Publishes the nick, rank and stars. A hidden rank is sent as unchanged; the service has no "no rank". */
    public Presence applyTo(Presence presence) {
        return presence.nick(nick).rank(HIDDEN.equals(rank) ? "" : rank).stars(stars);
    }

    private static String standard(String text) {
        String upper = text.toUpperCase(Locale.ROOT);
        for (String known : RANKS) if (known.equals(upper)) return known;
        return text;
    }
}
