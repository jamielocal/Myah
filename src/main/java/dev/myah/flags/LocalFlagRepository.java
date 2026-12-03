package dev.myah.flags;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.myah.api.flags.PlayerFlag;
import dev.myah.api.flags.PlayerFlagResult;
import dev.myah.core.TaskExecutor;
import dev.myah.debug.MyahLog;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public final class LocalFlagRepository {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path file;
    private final TaskExecutor executor;
    private final List<LocalPlayerFlag> flags = new ArrayList<LocalPlayerFlag>();

    public LocalFlagRepository(File configDirectory, TaskExecutor executor) {
        file = configDirectory.toPath().resolve("myah").resolve("flags.json");
        this.executor = executor;
    }

    public synchronized void load() {
        flags.clear();
        if (!Files.isRegularFile(file)) return;
        try {
            LocalFlagFile data = GSON.fromJson(new String(Files.readAllBytes(file), StandardCharsets.UTF_8), LocalFlagFile.class);
            if (data != null && data.flags != null) flags.addAll(data.flags);
        } catch (Exception exception) {
            MyahLog.warn("Could not read local flag database; keeping it untouched", exception);
        }
    }

    public synchronized LocalPlayerFlag upsert(UUID uuid, String name, String tag, String note) {
        String id = UuidNormalizer.canonical(uuid);
        for (LocalPlayerFlag value : flags) {
            if (id.equalsIgnoreCase(value.uuid)) {
                value.lastKnownName = name;
                value.tag = sanitizeTag(tag);
                value.note = note == null ? "" : note.trim();
                value.updatedAt = System.currentTimeMillis();
                saveAsync();
                return value;
            }
        }
        LocalPlayerFlag added = new LocalPlayerFlag(id, name, sanitizeTag(tag), note == null ? "" : note.trim(), System.currentTimeMillis());
        flags.add(added);
        saveAsync();
        return added;
    }

    public synchronized boolean remove(UUID uuid) {
        String id = UuidNormalizer.canonical(uuid);
        for (int i = flags.size() - 1; i >= 0; i--) {
            if (id.equalsIgnoreCase(flags.get(i).uuid)) {
                flags.remove(i);
                saveAsync();
                return true;
            }
        }
        return false;
    }

    public synchronized LocalPlayerFlag get(UUID uuid) {
        for (LocalPlayerFlag flag : flags) if (uuid.toString().equalsIgnoreCase(flag.uuid)) return flag;
        return null;
    }

    public synchronized List<LocalPlayerFlag> search(String query) {
        String needle = query == null ? "" : query.trim().toLowerCase();
        List<LocalPlayerFlag> result = new ArrayList<LocalPlayerFlag>();
        for (LocalPlayerFlag flag : flags) {
            if (needle.isEmpty() || contains(flag.uuid, needle) || contains(flag.lastKnownName, needle) || contains(flag.tag, needle) || contains(flag.note, needle)) result.add(flag);
        }
        Collections.sort(result, new Comparator<LocalPlayerFlag>() { @Override public int compare(LocalPlayerFlag a, LocalPlayerFlag b) { return Long.compare(b.updatedAt, a.updatedAt); } });
        return result;
    }

    public synchronized PlayerFlagResult asProviderResult(UUID uuid) {
        LocalPlayerFlag flag = get(uuid);
        if (flag == null) return PlayerFlagResult.empty("local", uuid, "AVAILABLE");
        return new PlayerFlagResult("local", uuid, Collections.singletonList(new PlayerFlag("local", flag.tag, flag.note, 1D, flag.updatedAt)), "AVAILABLE", System.currentTimeMillis());
    }

    public synchronized void importJson(String json, boolean replace) {
        LocalFlagFile imported = GSON.fromJson(json, LocalFlagFile.class);
        if (imported == null || imported.flags == null) throw new IllegalArgumentException("The flag import is empty or malformed");
        if (replace) flags.clear();
        for (LocalPlayerFlag flag : imported.flags) {
            UUID id = UuidNormalizer.parse(flag.uuid);
            upsert(id, flag.lastKnownName, flag.tag, flag.note);
        }
        saveAsync();
    }

    public synchronized String exportJson() {
        LocalFlagFile data = new LocalFlagFile();
        data.flags.addAll(flags);
        return GSON.toJson(data);
    }

    public synchronized int size() { return flags.size(); }

    private void saveAsync() {
        executor.submit(new Runnable() { @Override public void run() { saveNow(); } });
    }

    private synchronized void saveNow() {
        try {
            Files.createDirectories(file.getParent());
            Path temporary = file.resolveSibling("flags.json.tmp");
            Files.write(temporary, exportJson().getBytes(StandardCharsets.UTF_8));
            try { Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (Exception ignored) { Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING); }
        } catch (Exception exception) {
            MyahLog.warn("Could not save local flags", exception);
        }
    }

    private static String sanitizeTag(String tag) {
        String value = tag == null ? "Custom" : tag.trim();
        if (value.isEmpty()) value = "Custom";
        return value.length() > 32 ? value.substring(0, 32) : value;
    }
    private static boolean contains(String value, String needle) { return value != null && value.toLowerCase().contains(needle); }
}
