package dev.myah.alert;

public final class TrapEvent {
    private final String type;
    private final String message;
    private final long timestamp;
    public TrapEvent(String type, String message) { this.type = type; this.message = message; timestamp = System.currentTimeMillis(); }
    public String getType() { return type; }
    public String getMessage() { return message; }
    public long getTimestamp() { return timestamp; }
}

