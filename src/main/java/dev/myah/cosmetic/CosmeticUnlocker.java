package dev.myah.cosmetic;

import dev.myah.config.MyahConfig;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Local-only cosmetic unlock state.
 *
 * Every mutation is in-memory plus a config write; nothing leaves the machine. The service
 * answers "do I own this" for Lunar's client-side ownership checks so its own renderer draws
 * the entry, and never alters what the account actually owns. Other players keep seeing the
 * real cosmetics, because the answer never travels over the network.
 *
 * Lunar identifies cosmetics by integer id, so the whole unlocker works in ints and does not
 * need a catalogue match: an id Lunar reports is owned if the local set says so.
 */
public final class CosmeticUnlocker {
    private final MyahConfig config;
    private final Runnable save;
    private final Set<Integer> unlocked = new LinkedHashSet<Integer>();
    private final Map<String, Integer> equipped = new LinkedHashMap<String, Integer>();
    private String status = "Idle";

    public CosmeticUnlocker(MyahConfig config, Runnable save) {
        this.config = config;
        this.save = save;
        sync();
    }

    /**
     * Turns the unlocker on and persists it. Called once when myah is injected into Lunar so
     * the wardrobe is already live without the owner toggling anything per session.
     */
    public void forceEnable() {
        if (config.cosmetics.enabled && config.cosmetics.unlockAll) return;
        config.cosmetics.enabled = true;
        config.cosmetics.unlockAll = true;
        status = "Enabled automatically at injection";
        if (save != null) save.run();
    }

    /** Rebuilds local state from config. Safe on the client thread. */
    public void sync() {
        unlocked.clear();
        equipped.clear();
        MyahConfig.Cosmetics settings = config.cosmetics;
        if (settings.unlockedIds != null) {
            for (Integer id : settings.unlockedIds) {
                if (id != null) unlocked.add(id);
            }
        }
        if (settings.equippedBySlot != null) {
            for (Map.Entry<String, Integer> entry : settings.equippedBySlot.entrySet()) {
                String slot = normalizeSlot(entry.getKey());
                if (slot != null && entry.getValue() != null) equipped.put(slot, entry.getValue());
            }
        }
    }

    public boolean enabled() { return config.cosmetics.enabled && config.cosmetics.unlockAll; }

    /**
     * True when every cosmetic is owned rather than a picked set. Lets the bridge use one ingest
     * for the whole registry instead of tracking ids.
     */
    public boolean ownsAll() { return enabled(); }

    /** Wardrobe rows: everything while unlock-all is on, otherwise only local unlocks. */
    public List<CosmeticCatalog.Entry> visible(String slot) {
        List<CosmeticCatalog.Entry> out = new ArrayList<CosmeticCatalog.Entry>();
        for (CosmeticCatalog.Entry entry : CosmeticCatalog.entries(slot)) {
            if (enabled() || owns(entry.slot, entry.id)) out.add(entry);
        }
        return out;
    }

    /** Ownership answer for the local player. Lunar asks this; the account is untouched. */
    public boolean owns(String slot, int id) {
        if (!config.cosmetics.enabled) return false;
        if (config.cosmetics.unlockAll) return true;
        return unlocked.contains(id);
    }

    /**
     * Ownership for a bare id, which is all Lunar's payload gives us. Unlock-all covers every
     * id; otherwise only ids in the local set are owned.
     */
    public boolean owns(int id) {
        if (!config.cosmetics.enabled) return false;
        return config.cosmetics.unlockAll || unlocked.contains(id);
    }

    public boolean ownsById(Integer id) { return id != null && owns(id.intValue()); }

    public Integer equippedId(String slot) { return equipped.get(normalizeSlot(slot)); }

    public boolean equip(String slot, int id) {
        String normalizedSlot = normalizeSlot(slot);
        if (normalizedSlot == null || !CosmeticCatalog.activeSlots().contains(normalizedSlot)) {
            status = "Unknown slot " + slot;
            return false;
        }
        if (!owns(normalizedSlot, id)) {
            status = "Not unlocked: " + CosmeticCatalog.nameOf(id, normalizedSlot);
            return false;
        }
        equipped.put(normalizedSlot, id);
        persist();
        status = "Equipped " + CosmeticCatalog.nameOf(id, normalizedSlot);
        return true;
    }

    public boolean unequip(String slot) {
        String normalizedSlot = normalizeSlot(slot);
        if (normalizedSlot == null) return false;
        if (equipped.remove(normalizedSlot) == null) return false;
        persist();
        status = "Cleared " + normalizedSlot;
        return true;
    }

    /** Adds a bare id to the local set; used when Lunar itself reports what it would render. */
    public boolean unlock(int id) {
        if (!unlocked.add(id)) {
            status = "Already unlocked: " + CosmeticCatalog.nameOf(id, null);
            return false;
        }
        persist();
        status = "Unlocked " + CosmeticCatalog.nameOf(id, null);
        return true;
    }

    public boolean unlock(String slot, int id) {
        boolean changed = unlocked.add(id);
        if (changed) {
            persist();
            status = "Unlocked " + CosmeticCatalog.nameOf(id, slot);
        }
        return changed;
    }

    public boolean lock(int id) {
        if (!unlocked.remove(id)) return false;
        for (Map.Entry<String, Integer> entry : new ArrayList<Map.Entry<String, Integer>>(equipped.entrySet())) {
            if (entry.getValue() != null && entry.getValue().intValue() == id) equipped.remove(entry.getKey());
        }
        persist();
        status = "Locked " + CosmeticCatalog.nameOf(id, null);
        return true;
    }

    public void unlockAll() {
        unlocked.clear();
        for (CosmeticCatalog.Entry entry : flatten()) unlocked.add(entry.id);
        persist();
        status = "Unlocked " + unlocked.size() + " wardrobe ids locally";
    }

    public void lockAll() {
        unlocked.clear();
        equipped.clear();
        persist();
        status = "All local cosmetics locked";
    }

    /** Snapshot for the bridge and the UI; never mutated by callers. */
    public List<Integer> unlockedIds() { return Collections.unmodifiableList(new ArrayList<Integer>(unlocked)); }

    public int unlockedCount() { return config.cosmetics.unlockAll ? CosmeticCatalog.total() : unlocked.size(); }

    public String status() { return status; }
    public void status(String value) { status = value; }

    private void persist() {
        config.cosmetics.unlockedIds = new ArrayList<Integer>(unlocked);
        config.cosmetics.equippedBySlot = new LinkedHashMap<String, Integer>(equipped);
        if (save != null) save.run();
    }

    private static List<CosmeticCatalog.Entry> flatten() {
        List<CosmeticCatalog.Entry> all = new ArrayList<CosmeticCatalog.Entry>();
        if (CosmeticCatalog.hasLive()) {
            all.addAll(CosmeticCatalog.liveAll());
            return all;
        }
        for (String slot : CosmeticCatalog.SLOTS) all.addAll(CosmeticCatalog.entries(slot));
        return all;
    }

    private static String normalizeSlot(String slot) {
        if (slot == null) return null;
        String text = slot.trim().toLowerCase(Locale.ROOT);
        return text.isEmpty() ? null : text;
    }
}
