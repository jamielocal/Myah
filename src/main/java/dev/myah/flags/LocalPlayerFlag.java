package dev.myah.flags;

public final class LocalPlayerFlag {
    public String uuid;
    public String lastKnownName;
    public String tag;
    public String note;
    public long createdAt;
    public long updatedAt;

    public LocalPlayerFlag() { }

    public LocalPlayerFlag(String uuid, String lastKnownName, String tag, String note, long now) {
        this.uuid = uuid;
        this.lastKnownName = lastKnownName;
        this.tag = tag;
        this.note = note;
        this.createdAt = now;
        this.updatedAt = now;
    }
}

