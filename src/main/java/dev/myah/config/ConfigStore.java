package dev.myah.config;

import dev.myah.core.TaskExecutor;
import dev.myah.debug.MyahLog;
import java.io.File;
import java.nio.file.Path;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class ConfigStore {
    private final Path file;
    private final TaskExecutor executor;
    private volatile MyahConfig config;
    private volatile ScheduledFuture<?> pendingSave;

    public ConfigStore(File minecraftConfigDirectory, TaskExecutor executor) {
        this.file = minecraftConfigDirectory.toPath().resolve("myah").resolve("config.json");
        this.executor = executor;
    }

    public void load() {
        config = JsonFiles.read(file, MyahConfig.class, new MyahConfig());
        config.migrate();
    }

    public MyahConfig get() {
        return config;
    }

    public synchronized void saveSoon() {
        if (pendingSave != null) {
            pendingSave.cancel(false);
        }
        pendingSave = executor.scheduler().schedule(new Runnable() {
            @Override
            public void run() {
                saveNow();
            }
        }, 700L, TimeUnit.MILLISECONDS);
    }

    public void saveNow() {
        try {
            JsonFiles.writeAtomically(file, config);
        } catch (Exception exception) {
            MyahLog.warn("Could not save myah settings", exception);
        }
    }
}

