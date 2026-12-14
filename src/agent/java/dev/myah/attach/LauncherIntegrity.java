package dev.myah.attach;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.myah.update.ReleaseTrust;
import dev.myah.update.UpdateManifest;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/** Pinned ML-DSA trust for every executable, library and mod in a launcher image. */
public final class LauncherIntegrity {
    public static final String FILE_NAME = "bundle.json";
    private static final long MAX_FILE_SIZE = 536870912L;

    private LauncherIntegrity() { }

    public static Path imageRoot(Path directory) throws IOException {
        Path root = directory.toAbsolutePath().normalize();
        if (Files.isRegularFile(root.resolve(FILE_NAME))) return root;
        if (root.getParent() != null && Files.isRegularFile(root.getParent().resolve(FILE_NAME))) return root.getParent();
        throw new IOException("Signed launcher bundle is missing; use a complete current launcher package");
    }

    public static String verifyDirectory(Path root) throws IOException {
        return verifyDirectory(root, ReleaseTrust.PUBLIC_KEY_PEM);
    }

    public static String verifyDirectory(Path root, String publicKey) throws IOException {
        root = root.toAbsolutePath().normalize();
        Path manifest = root.resolve(FILE_NAME);
        if (Files.isSymbolicLink(root) || Files.isSymbolicLink(manifest) || Files.size(manifest) > 1048576L) {
            throw new IOException("Invalid launcher bundle");
        }
        JsonObject bundle;
        TreeMap<String, JsonObject> files = new TreeMap<String, JsonObject>();
        try {
            bundle = new JsonParser().parse(new String(Files.readAllBytes(manifest), StandardCharsets.UTF_8)).getAsJsonObject();
            String version = bundle.get("version").getAsString();
            if (!version.matches("\\d{6}-main \\(beta\\)") || !"ML-DSA-65".equals(bundle.get("signatureAlgorithm").getAsString())) {
                throw new IOException("Unsupported launcher bundle signature");
            }
            StringBuilder canonical = new StringBuilder("myah-launcher-bundle-v1\nML-DSA-65\n" + version + "\n");
            for (JsonElement element : bundle.getAsJsonArray("files")) {
                JsonObject file = element.getAsJsonObject();
                String name = file.get("path").getAsString();
                safePath(root, name);
                long size = file.get("size").getAsLong();
                if (size < 0 || size > MAX_FILE_SIZE || !file.get("sha256").getAsString().matches("[0-9a-f]{64}")
                        || files.put(name, file) != null || files.size() > 4096 || FILE_NAME.equals(name)) {
                    throw new IOException("Invalid launcher file entry");
                }
            }
            if (files.isEmpty()) throw new IOException("Empty launcher bundle");
            for (Map.Entry<String, JsonObject> entry : files.entrySet()) {
                canonical.append(entry.getKey()).append('\n').append(entry.getValue().get("size").getAsLong()).append('\n')
                    .append(entry.getValue().get("sha256").getAsString()).append('\n');
            }
            if (!UpdateManifest.verifySignature("ML-DSA-65", publicKey, canonical.toString().getBytes(StandardCharsets.UTF_8), bundle.get("signature").getAsString())) {
                throw new IOException("Launcher bundle signature rejected");
            }
        } catch (RuntimeException failure) {
            throw new IOException("Invalid launcher bundle metadata", failure);
        }
        for (Map.Entry<String, JsonObject> entry : files.entrySet()) {
            verifyFile(safePath(root, entry.getKey()), entry.getValue().get("size").getAsLong(), entry.getValue().get("sha256").getAsString());
        }
        final Path image = root;
        try (Stream<Path> paths = Files.walk(root)) {
            java.util.Iterator<Path> iterator = paths.iterator();
            while (iterator.hasNext()) {
                Path path = iterator.next();
                String name = image.relativize(path).toString().replace('\\', '/');
                if (Files.isSymbolicLink(path) || !Files.isDirectory(path) && !FILE_NAME.equals(name) && !files.containsKey(name)) {
                    throw new IOException("Unexpected or linked file in launcher package");
                }
            }
        }
        return bundle.get("version").getAsString();
    }

    public static void verifyMod(Path mod) throws IOException {
        Path file = mod.toAbsolutePath().normalize();
        Path directory = file.getParent();
        try {
            Path root = imageRoot(directory);
            verifyDirectory(root);
            if (!file.startsWith(root)) throw new IOException("Mod is outside signed launcher image");
            return;
        } catch (IOException missingOrInvalidBundle) {
            // Explicit external --mod files need their own pinned, signed release metadata.
            Path sidecar = file.resolveSibling(file.getFileName() + ".manifest.json");
            if (!Files.isRegularFile(sidecar) || Files.size(sidecar) > 32768L) throw missingOrInvalidBundle;
            try {
                UpdateManifest manifest = UpdateManifest.parse(new String(Files.readAllBytes(sidecar), StandardCharsets.UTF_8));
                if (!"ML-DSA-65".equals(manifest.signatureAlgorithm) || !manifest.verifies(ReleaseTrust.PUBLIC_KEY_PEM)) {
                    throw new IOException("Mod signature rejected");
                }
                verifyFile(file, manifest.size, manifest.sha256);
            } catch (RuntimeException failure) { throw new IOException("Invalid mod signature metadata", failure); }
        }
    }

    public static void verifyFile(Path file, long size, String expectedHash) throws IOException {
        if (Files.isSymbolicLink(file) || !Files.isRegularFile(file) || Files.size(file) != size) throw new IOException("Signed file size rejected");
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            long total = 0;
            try (InputStream source = Files.newInputStream(file)) {
                byte[] buffer = new byte[65536];
                for (int count; (count = source.read(buffer)) != -1;) {
                    total += count;
                    if (total > size) throw new IOException("Signed file grew during verification");
                    hash.update(buffer, 0, count);
                }
            }
            StringBuilder actual = new StringBuilder();
            for (byte part : hash.digest()) actual.append(String.format(java.util.Locale.ROOT, "%02x", part & 255));
            if (total != size || !expectedHash.equals(actual.toString())) throw new IOException("Signed file hash rejected");
        } catch (java.security.NoSuchAlgorithmException unavailable) { throw new IOException(unavailable); }
    }

    public static Path safePath(Path root, String name) throws IOException {
        if (name.isEmpty() || name.indexOf('\\') >= 0 || name.indexOf(':') >= 0 || name.startsWith("/") || name.indexOf('\n') >= 0 || name.indexOf('\r') >= 0) {
            throw new IOException("Unsafe launcher path");
        }
        for (String component : name.split("/")) {
            if (component.isEmpty() || component.equals(".") || component.equals("..") || component.endsWith(".") || component.endsWith(" ")
                    || component.matches("(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])(?:\\..*)?")) throw new IOException("Non-canonical launcher path");
        }
        Path path;
        try { path = root.resolve(name).normalize(); }
        catch (java.nio.file.InvalidPathException invalid) { throw new IOException("Invalid launcher path", invalid); }
        if (!path.startsWith(root) || path.equals(root)) throw new IOException("Launcher path escapes image");
        for (Path component : root.relativize(path)) {
            String value = component.toString();
            if (value.equals(".") || value.equals("..") || value.endsWith(".") || value.endsWith(" ")) throw new IOException("Ambiguous launcher path");
        }
        Path current = root;
        for (Path part : root.relativize(path)) {
            current = current.resolve(part);
            if (Files.isSymbolicLink(current)) throw new IOException("Linked launcher path");
        }
        return path;
    }
}
