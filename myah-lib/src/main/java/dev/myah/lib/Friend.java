package dev.myah.lib;

public final class Friend {
    public final String username;
    public final String minecraftName;
    public final String server;

    Friend(String username, String minecraftName, String server) {
        this.username = username;
        this.minecraftName = minecraftName;
        this.server = server;
    }

    public boolean online() { return !minecraftName.isEmpty(); }
}
