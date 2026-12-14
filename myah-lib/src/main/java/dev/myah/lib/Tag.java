package dev.myah.lib;

/** A warning attached to a player. */
public final class Tag {
    /** "myah" (reviewed community tag), "urchin", or "local" (your own). */
    public final String source;
    public final String label;
    public final String reason;

    public Tag(String source, String label, String reason) {
        this.source = source == null ? "" : source;
        this.label = clip(label, 32);
        this.reason = clip(reason, 160);
    }

    /** Server text is trimmed and stripped of formatting so it is safe to draw. */
    private static String clip(String value, int max) {
        String text = MyahFormat.strip(value).replace('\n', ' ').replace('\r', ' ').trim();
        return text.length() > max ? text.substring(0, max) : text;
    }

    @Override public String toString() { return source + ":" + label; }
}
