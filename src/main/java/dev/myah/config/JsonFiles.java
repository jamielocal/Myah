package dev.myah.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.myah.debug.MyahLog;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

final class JsonFiles {
    static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private JsonFiles() {
    }

    static <T> T read(Path file, Class<T> type, T fallback) {
        if (!Files.isRegularFile(file)) {
            return fallback;
        }
        try {
            String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            T value = GSON.fromJson(text, type);
            return value == null ? fallback : value;
        } catch (Exception exception) {
            MyahLog.warn("Could not read " + file.getFileName() + "; using safe defaults", exception);
            return fallback;
        }
    }

    static void writeAtomically(Path file, Object value) throws IOException {
        Files.createDirectories(file.getParent());
        Path temporary = file.resolveSibling(file.getFileName().toString() + ".tmp");
        Files.write(temporary, GSON.toJson(value).getBytes(StandardCharsets.UTF_8));
        try {
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}

