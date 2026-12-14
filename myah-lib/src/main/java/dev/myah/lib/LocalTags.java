package dev.myah.lib;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Your own player tags, kept in memory. Save {@link #toJson} wherever you like. */
public final class LocalTags {
    private final Map<UUID, Tag> tags = new LinkedHashMap<UUID, Tag>();

    public void add(UUID player, String label, String reason) { tags.put(player, new Tag("local", label, reason)); }
    public boolean remove(UUID player) { return tags.remove(player) != null; }
    public List<Tag> get(UUID player) {
        Tag tag = tags.get(player);
        return tag == null ? Collections.<Tag>emptyList() : Collections.singletonList(tag);
    }

    public String toJson() {
        JsonObject root = new JsonObject();
        for (Map.Entry<UUID, Tag> entry : tags.entrySet()) {
            JsonObject value = new JsonObject();
            value.addProperty("label", entry.getValue().label);
            value.addProperty("reason", entry.getValue().reason);
            root.add(entry.getKey().toString(), value);
        }
        return root.toString();
    }

    /** Replaces the current tags. Entries that cannot be read are skipped. */
    public void load(String json) {
        tags.clear();
        if (json == null || json.trim().isEmpty()) return;
        try {
            for (Map.Entry<String, JsonElement> entry : new JsonParser().parse(json).getAsJsonObject().entrySet()) {
                try {
                    JsonObject value = entry.getValue().getAsJsonObject();
                    add(UUID.fromString(entry.getKey()), Json.string(value, "label"), Json.string(value, "reason"));
                } catch (RuntimeException badEntry) {
                    // keep the readable ones
                }
            }
        } catch (RuntimeException notJson) {
            tags.clear();
        }
    }
}
