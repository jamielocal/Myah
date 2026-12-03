package dev.myah.api.flags;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public final class PlayerFlagResult {
    private final String providerId;
    private final UUID uuid;
    private final List<PlayerFlag> flags;
    private final String status;
    private final long timestamp;

    public PlayerFlagResult(String providerId, UUID uuid, List<PlayerFlag> flags, String status, long timestamp) {
        this.providerId = providerId;
        this.uuid = uuid;
        this.flags = Collections.unmodifiableList(new ArrayList<PlayerFlag>(flags));
        this.status = status;
        this.timestamp = timestamp;
    }
    public static PlayerFlagResult empty(String providerId, UUID uuid, String status) { return new PlayerFlagResult(providerId, uuid, Collections.<PlayerFlag>emptyList(), status, System.currentTimeMillis()); }
    public String getProviderId() { return providerId; }
    public UUID getUuid() { return uuid; }
    public List<PlayerFlag> getFlags() { return flags; }
    public String getStatus() { return status; }
    public long getTimestamp() { return timestamp; }
}

