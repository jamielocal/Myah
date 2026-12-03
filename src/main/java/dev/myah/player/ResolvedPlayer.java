package dev.myah.player;

import java.util.UUID;

public final class ResolvedPlayer {
    private final UUID uuid;
    private final String name;
    public ResolvedPlayer(UUID uuid, String name) { this.uuid = uuid; this.name = name; }
    public UUID getUuid() { return uuid; }
    public String getName() { return name; }
}

