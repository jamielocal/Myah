package dev.myah.config;

import dev.myah.core.TaskExecutor;
import dev.myah.debug.MyahLog;
import java.io.File;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** Private UUID-based observations, separate from manually assigned or remote player flags. */
public final class AnticheatMemoryStore {
    private final Path file;
    private final TaskExecutor executor;
    private final Map<String, Entry> entries = new LinkedHashMap<String, Entry>();
    private ScheduledFuture<?> pending;
    private long revision;

    public AnticheatMemoryStore(File directory, TaskExecutor executor) {
        file = directory.toPath().resolve("myah").resolve("anticheat-memory.json");
        this.executor = executor;
    }

    public void load() {
        long before;
        synchronized (this) { before = revision; }
        Data data = JsonFiles.read(file, Data.class, new Data());
        synchronized (this) {
            if (before != revision) return;
            if (data.entries != null) for (Map.Entry<String, Entry> value : data.entries.entrySet()) {
                try {
                    UUID.fromString(value.getKey());
                    Entry entry = value.getValue();
                    if (entry != null && entry.check != null) entries.putIfAbsent(value.getKey(), entry);
                } catch (IllegalArgumentException ignored) { }
            }
            trim();
        }
    }

    public synchronized void record(UUID uuid, String name, String check, long now) {
        entries.remove(uuid.toString());
        entries.put(uuid.toString(), new Entry(name, check, now));
        trim();
        scheduleSave();
    }

    public synchronized String previousCheck(UUID uuid) {
        Entry value = entries.get(uuid.toString());
        return value == null ? null : value.check;
    }

    public synchronized int size() { return entries.size(); }

    public synchronized void clear() {
        entries.clear();
        revision++;
        scheduleSave();
    }

    private void trim() {
        while (entries.size() > 5000) entries.remove(entries.keySet().iterator().next());
    }

    private void scheduleSave() {
        if (executor == null) return;
        if (pending != null) pending.cancel(false);
        pending = executor.scheduler().schedule(this::saveNow, 700L, TimeUnit.MILLISECONDS);
    }

    public void saveNow() {
        // Serialize writes together, but keep disk work outside the entries lock used by client ticks.
        synchronized (file) {
            Data data = new Data();
            synchronized (this) { data.entries.putAll(entries); }
            try { JsonFiles.writeAtomically(file, data); }
            catch (Exception exception) { MyahLog.warn("Could not save AntiCheat memory", exception); }
        }
    }

    private static final class Data { Map<String, Entry> entries = new LinkedHashMap<String, Entry>(); }
    private static final class Entry {
        String name;
        String check;
        long lastFlag;
        Entry(String name, String check, long lastFlag) { this.name = name; this.check = check; this.lastFlag = lastFlag; }
    }
}
