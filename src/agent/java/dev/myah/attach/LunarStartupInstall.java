package dev.myah.attach;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/** Installs a verified, stable app image before pointing Lunar's JVM arguments at it. */
final class LunarStartupInstall {
    private LunarStartupInstall() { }

    static Path install(Path image, Path destination, Path lunarRoot) throws Exception {
        Path settings = lunarRoot.resolve("settings/launcher.json");
        if (!Files.isRegularFile(settings)) throw new IllegalArgumentException("Launch Lunar once before installing.");
        Path target = stage(image, destination);
        Path executable = java.nio.file.Paths.get(System.getenv("LOCALAPPDATA"), "Programs", "Lunar Client", "Lunar Client.exe");
        LunarSettingsBridge.install(executable, target.resolve("app/myah-runtime-agent.jar"), destination);
        return target;
    }

    static Path stage(Path image, Path destination) throws Exception {
        String version = LauncherIntegrity.verifyDirectory(image);
        byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(image.resolve("bundle.json")));
        StringBuilder hashText = new StringBuilder();
        for (byte value : digest) hashText.append(String.format("%02x", value & 255));
        String hash = hashText.toString();
        Path target = destination.resolve(version.substring(0, 6) + "-" + hash.substring(0, 16));
        Files.createDirectories(destination);
        if (Files.isSymbolicLink(destination) || Files.isSymbolicLink(target)) throw new IOException("Linked install directory");
        if (!Files.exists(target)) {
            Path staging = Files.createTempDirectory(destination, ".install-");
            try {
                try (Stream<Path> paths = Files.walk(image)) {
                    java.util.Iterator<Path> iterator = paths.iterator();
                    while (iterator.hasNext()) {
                        Path source = iterator.next(), output = staging.resolve(image.relativize(source));
                        if (Files.isDirectory(source)) Files.createDirectories(output);
                        else Files.copy(source, output);
                    }
                }
                LauncherIntegrity.verifyDirectory(staging);
                Files.move(staging, target);
            } finally {
                if (Files.exists(staging)) {
                    try (Stream<Path> paths = Files.walk(staging)) {
                        java.util.Iterator<Path> iterator = paths.sorted(java.util.Comparator.reverseOrder()).iterator();
                        while (iterator.hasNext()) Files.delete(iterator.next());
                    }
                }
            }
        }
        LauncherIntegrity.verifyDirectory(target);
        return target;
    }

}
