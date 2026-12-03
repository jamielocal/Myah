package dev.myah.notification;

public final class Notification {
    private final String title;
    private final String message;
    private final NotificationType type;
    private final long createdAt;
    private final long durationMs;
    private final String duplicateKey;
    private final boolean toggle;

    Notification(String title, String message, NotificationType type, long durationMs, String duplicateKey) {
        this(title, message, type, durationMs, duplicateKey, false);
    }

    Notification(String title, String message, NotificationType type, long durationMs, String duplicateKey, boolean toggle) {
        this.title = title;
        this.message = message;
        this.type = type;
        this.createdAt = System.currentTimeMillis();
        this.durationMs = durationMs;
        this.duplicateKey = duplicateKey;
        this.toggle = toggle;
    }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public NotificationType getType() { return type; }
    public long getCreatedAt() { return createdAt; }
    public long getDurationMs() { return durationMs; }
    public String getDuplicateKey() { return duplicateKey; }
    public boolean isToggle() { return toggle; }
    public boolean expired(long now) { return now - createdAt > durationMs + 220L; }
    public float alpha(long now) {
        float in = Math.max(0F, Math.min(1F, (now - createdAt) / 180F));
        float out = Math.min(1F, Math.max(0F, (createdAt + durationMs + 220L - now) / 220F));
        float progress = Math.min(in, out);
        return progress * progress * (3F - 2F * progress);
    }
}

