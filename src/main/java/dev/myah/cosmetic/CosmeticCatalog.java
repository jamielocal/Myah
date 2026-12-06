package dev.myah.cosmetic;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Local catalogue of Lunar cosmetic slots and the numeric ids its protocol uses.
 *
 * Lunar identifies a cosmetic by an integer ({@code OwnedCosmetic.getCosmeticId()} and
 * {@code EquippedCosmetic.getCosmeticId()} are both {@code int}), so the unlocker works in
 * integers end to end and only formats names for the wardrobe UI. The ids listed here are
 * local labels for the wardrobe; anything Lunar actually renders is driven by whatever ids
 * its own payload carries, which the bridge accepts without needing a catalogue match.
 * Nothing here is uploaded and no network call is made.
 */
public final class CosmeticCatalog {
    /**
     * Stable slot order, lowercased from Lunar's own {@code com.moonsworth.lunar.client.v.b.c}
     * category enum (verified with {@code javap} against the live {@code lunar.jar}). Using its
     * exact names keeps slots in the wardrobe comparable to whatever {@code bOq()} reports, and
     * the {@code slot} of a live entry is derived by lowercasing the enum constant.
     */
    public static final List<String> SLOTS = Collections.unmodifiableList(Arrays.asList(
        "cloak", "headwear", "hat", "bandanna", "glasses", "mask", "pet", "companion",
        "bodywear_ui", "backpack", "bodywear", "neckwear", "wings", "belts", "shoes",
        "wristwear", "shields", "auras", "suits", "item", "sword", "pickaxe", "axe",
        "shovel", "hoe", "hand", "dev_cosmetics"));

    public static final class Entry {
        public final String slot;
        public final int id;
        public final String name;
        public final String rarity;

        Entry(String slot, int id, String name, String rarity) {
            this.slot = slot;
            this.id = id;
            this.name = name;
            this.rarity = rarity;
        }

        public String display() {
            return rarity == null || rarity.isEmpty() ? name : name + " (" + rarity + ")";
        }
        public String key() { return slot + ":" + id; }
    }

    private static final Map<String, List<Entry>> BY_SLOT = new LinkedHashMap<String, List<Entry>>();
    private static final Map<String, Entry> BY_KEY = new LinkedHashMap<String, Entry>();
    private static final Map<Integer, List<Entry>> BY_ID = new LinkedHashMap<Integer, List<Entry>>();

    /** Ids Lunar's own registry reported this session; empty until the client is loaded. */
    private static volatile List<Entry> live = Collections.emptyList();
    /** Same entries grouped by slot, so {@link #entries(String)} is a map hit, not a scan. */
    private static volatile Map<String, List<Entry>> liveBySlot = Collections.emptyMap();
    /** Live entries grouped by id, so name lookups do not scan the whole registry. */
    private static volatile Map<Integer, Entry> liveById = Collections.emptyMap();
    private static volatile long liveStamp;

    /**
     * Replaces the local table with rows read from Lunar's live registry. Called from the client
     * tick, so the wardrobe shows what this Lunar build actually ships instead of a guess.
     *
     * @param rows {@code [id(Integer), name(String), category(String)]}, as produced by
     *             {@link LunarCosmeticBridge#liveRegistry()}
     */
    public static synchronized void adoptLive(List<Object[]> rows) {
        if (rows == null || rows.isEmpty()) return;
        List<Entry> entries = new ArrayList<Entry>(rows.size());
        for (Object[] row : rows) {
            if (row == null || row.length < 3) continue;
            if (!(row[0] instanceof Integer)) continue;
            int id = ((Integer) row[0]).intValue();
            String name = row[1] instanceof String ? (String) row[1] : "Cosmetic #" + id;
            String category = row[2] instanceof String ? (String) row[2] : "";
            entries.add(new Entry(category, id, name, ""));
        }
        if (entries.isEmpty()) return;
        Map<String, List<Entry>> bySlot = new LinkedHashMap<String, List<Entry>>();
        Map<Integer, Entry> byId = new LinkedHashMap<Integer, Entry>(Math.max(16, entries.size() * 2));
        for (Entry entry : entries) {
            List<Entry> bucket = bySlot.get(entry.slot);
            if (bucket == null) { bucket = new ArrayList<Entry>(); bySlot.put(entry.slot, bucket); }
            bucket.add(entry);
            if (!byId.containsKey(Integer.valueOf(entry.id))) byId.put(Integer.valueOf(entry.id), entry);
        }
        for (Map.Entry<String, List<Entry>> slot : bySlot.entrySet()) {
            slot.setValue(Collections.unmodifiableList(slot.getValue()));
        }
        liveBySlot = Collections.unmodifiableMap(bySlot);
        liveById = Collections.unmodifiableMap(byId);
        live = Collections.unmodifiableList(entries);
        liveStamp = System.currentTimeMillis();
    }

    /** Clears the adopted registry. Test seam; the client never needs to forget it. */
    static synchronized void resetLive() {
        live = Collections.emptyList();
        liveBySlot = Collections.emptyMap();
        liveById = Collections.emptyMap();
        liveStamp = 0L;
    }

    /** True once Lunar's own registry has been read this session. */
    public static boolean hasLive() { return !live.isEmpty(); }
    public static long liveStamp() { return liveStamp; }

    private static void add(String slot, int id, String name, String rarity) {
        Entry entry = new Entry(slot, id, name, rarity);
        List<Entry> entries = BY_SLOT.get(slot);
        if (entries == null) { entries = new ArrayList<Entry>(); BY_SLOT.put(slot, entries); }
        entries.add(entry);
        BY_KEY.put(entry.key(), entry);
        List<Entry> byId = BY_ID.get(id);
        if (byId == null) { byId = new ArrayList<Entry>(); BY_ID.put(id, byId); }
        byId.add(entry);
    }

    static {
        // Fallback labels only, used before Lunar's registry has been read this session. Once the
        // bridge adopts the live registry these are replaced wholesale; the ids here are local
        // labels and are never sent anywhere.
        add("cloak", 1, "Lunar 2017", "Legendary");
        add("cloak", 2, "Aurora", "Legendary");
        add("cloak", 3, "Nightfall", "Epic");
        add("cloak", 4, "Spectrum", "Epic");
        add("cloak", 5, "Ember", "Rare");

        add("wings", 10, "Angelic", "Legendary");
        add("wings", 11, "Demonic", "Legendary");
        add("wings", 12, "Cosmic", "Epic");
        add("wings", 13, "Fae", "Epic");
        add("wings", 14, "Shadow", "Rare");

        add("bandanna", 20, "Red Bandana", "Common");
        add("bandanna", 21, "Ice Bandanna", "Rare");
        add("bandanna", 22, "Void Bandanna", "Epic");

        add("hat", 30, "Party Hat", "Common");
        add("hat", 31, "Wizard Hat", "Rare");
        add("hat", 32, "Crown", "Legendary");
        add("hat", 33, "Halo", "Legendary");

        add("mask", 40, "Oni Mask", "Epic");
        add("mask", 41, "Plague Mask", "Rare");

        add("backpack", 50, "Jetpack", "Epic");
        add("backpack", 51, "Book Sack", "Rare");

        add("belts", 60, "Utility Belt", "Common");
        add("neckwear", 70, "Lunar Pendant", "Legendary");
        add("wristwear", 80, "Chrono", "Rare");
        add("shoes", 90, "Rocket Boots", "Epic");
        add("bodywear", 100, "Hoodie", "Common");
        add("suits", 110, "Tuxedo", "Rare");
        add("auras", 120, "Flame Aura", "Legendary");
        add("auras", 121, "Frost Aura", "Epic");
        add("companion", 130, "Baby Dragon", "Legendary");
        add("pet", 132, "Companion Cat", "Rare");
        add("headwear", 140, "Crown of Light", "Rare");
        add("shields", 150, "Lunar Shield", "Epic");
    }

    private CosmeticCatalog() { }

    public static List<Entry> entries(String slot) {
        String normalized = normalizeSlot(slot);
        Map<String, List<Entry>> slots = liveBySlot;
        if (!slots.isEmpty()) {
            // Once the live registry has been read it is the only source of truth: falling back to
            // the bundled table here would surface labels for cosmetics Lunar does not ship.
            List<Entry> liveEntries = slots.get(normalized);
            return liveEntries == null ? Collections.<Entry>emptyList() : liveEntries;
        }
        List<Entry> entries = BY_SLOT.get(normalized);
        return entries == null ? Collections.<Entry>emptyList() : Collections.unmodifiableList(entries);
    }

    /** Every cosmetic id Lunar's live registry reported, whatever its category. */
    public static List<Entry> liveAll() { return live; }

    /** Slots that actually have entries once the live registry has been read. */
    public static List<String> activeSlots() {
        if (live.isEmpty()) return SLOTS;
        List<String> out = new ArrayList<String>(liveBySlot.keySet());
        Collections.sort(out);
        return Collections.unmodifiableList(out);
    }

    public static Entry find(String slot, int id) {
        return BY_KEY.get(normalizeSlot(slot) + ":" + id);
    }

    /** Any wardrobe entry carrying this id, in slot order; null when unknown. */
    public static Entry findById(int id) {
        Map<Integer, Entry> byId = liveById;
        if (!byId.isEmpty()) return byId.get(Integer.valueOf(id));
        List<Entry> entries = BY_ID.get(id);
        return entries == null || entries.isEmpty() ? null : entries.get(0);
    }

    /** Display name for an arbitrary Lunar id, including ids outside this catalogue. */
    public static String nameOf(int id, String slot) {
        Map<Integer, Entry> byId = liveById;
        if (!byId.isEmpty()) {
            Entry liveEntry = byId.get(Integer.valueOf(id));
            if (liveEntry != null) return liveEntry.display();
            return "Cosmetic #" + id;
        }
        Entry entry = find(slot, id);
        if (entry != null) return entry.display();
        Entry any = findById(id);
        return any != null ? any.display() : "Cosmetic #" + id;
    }

    public static boolean isSlot(String slot) {
        return slot != null && BY_SLOT.containsKey(slot.trim().toLowerCase(Locale.ROOT));
    }

    public static boolean known(int id) { return BY_ID.containsKey(id); }

    public static int total() {
        if (!live.isEmpty()) return live.size();
        int total = 0;
        for (List<Entry> entries : BY_SLOT.values()) total += entries.size();
        return total;
    }

    private static String normalizeSlot(String slot) {
        return slot == null ? "" : slot.trim().toLowerCase(Locale.ROOT);
    }
}
