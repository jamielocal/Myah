package dev.myah.api.flags;

public final class PlayerFlag {
    private final String providerId;
    private final String tag;
    private final String description;
    private final double confidence;
    private final long timestamp;

    public PlayerFlag(String providerId, String tag, String description, double confidence, long timestamp) {
        this.providerId = providerId;
        this.tag = tag;
        this.description = description;
        this.confidence = confidence;
        this.timestamp = timestamp;
    }
    public String getProviderId() { return providerId; }
    public String getTag() { return tag; }
    public String getDescription() { return description; }
    public double getConfidence() { return confidence; }
    public long getTimestamp() { return timestamp; }
}

