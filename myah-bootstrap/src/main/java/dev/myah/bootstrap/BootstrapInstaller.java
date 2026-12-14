package dev.myah.bootstrap;

import dev.myah.api.network.TlsPolicy;
import dev.myah.attach.LauncherIntegrity;
import dev.myah.update.ReleaseTrust;
import dev.myah.update.UpdateManifest;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/** Background installation with signature checks before extraction, and verified offline fallback. */
public final class BootstrapInstaller {
    /** The signed manifest and archive come from the latest GitHub release; the manifest pins the archive URL. */
    public static final String MANIFEST_URL = "https://github.com/jamielocal/Myah/releases/latest/download/launcher.json";
    static final String DOWNLOAD_URL = "https://github.com/jamielocal/Myah/releases/latest/download/Myah.Launcher.zip";
    private static final int MAX_REDIRECTS = 5;

    private BootstrapInstaller() { }

    public static Path prepare(Path root, String manifestUrl) throws IOException {
        return prepare(root, manifestUrl, ReleaseTrust.PUBLIC_KEY_PEM);
    }

    static Path prepare(Path root, String manifestUrl, String key) throws IOException {
        root = root.toAbsolutePath().normalize(); Files.createDirectories(root);
        if (Files.isSymbolicLink(root) || Files.isSymbolicLink(root.resolve("versions"))) throw new IOException("Linked bootstrap installation");
        try (FileChannel channel = FileChannel.open(root.resolve("bootstrap.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock ignored = channel.lock()) {
            try {
                String body = fetch(manifestUrl);
                UpdateManifest manifest = trusted(body, key);
                if (!DOWNLOAD_URL.equals(manifest.url)) throw new IOException("Unexpected launcher download endpoint");
                Path cache = cachePath(root, manifest);
                if (Files.isDirectory(cache)) {
                    try { Path executable = verifyCache(cache, manifest, key); writeCurrent(root, cache); return executable; }
                    catch (IOException damaged) { Files.move(cache, cache.resolveSibling("quarantine-" + java.util.UUID.randomUUID())); }
                }
                Path download = Files.createTempFile(root, "launcher-", ".zip.part");
                try {
                    download(manifest.url, download, manifest.size);
                    return install(root, download, body, key);
                } finally { Files.deleteIfExists(download); }
            } catch (IOException | RuntimeException unavailable) {
                Path current = root.resolve("current");
                if (!Files.isRegularFile(current) || Files.size(current) > 128) throw new IOException("No verified cached launcher", unavailable);
                String id = new String(Files.readAllBytes(current), StandardCharsets.US_ASCII).trim();
                if (!id.matches("[0-9]{6}-[0-9a-f]{16}")) throw new IOException("Invalid cached launcher pointer");
                Path cache = root.resolve("versions").resolve(id);
                Path metadata = cache.resolve("release.json");
                if (Files.size(metadata) > 32768) throw new IOException("Cached launcher metadata too large");
                UpdateManifest manifest = trusted(new String(Files.readAllBytes(metadata), StandardCharsets.UTF_8), key);
                return verifyCache(cache, manifest, key);
            }
        }
    }

    static Path install(Path root, Path archive, String body, String key) throws IOException {
        UpdateManifest manifest = trusted(body, key);
        LauncherIntegrity.verifyFile(archive, manifest.size, manifest.sha256);
        Path versions = root.resolve("versions"); Files.createDirectories(versions);
        Path staging = Files.createTempDirectory(versions, ".staging-");
        try {
            Files.copy(archive, staging.resolve("release.zip"));
            extract(staging.resolve("release.zip"), staging);
            Files.write(staging.resolve("release.json"), body.getBytes(StandardCharsets.UTF_8));
            verifyCache(staging, manifest, key);
            Path destination = cachePath(root, manifest);
            Files.move(staging, destination);
            writeCurrent(root, destination);
            return destination.resolve("Myah Launcher/Myah Launcher.exe");
        } finally {
            if (Files.exists(staging)) {
                // Only this invocation's staging tree may be removed; never follow links or touch installs.
                if (!staging.toAbsolutePath().normalize().startsWith(versions.toAbsolutePath().normalize())
                        || !staging.getFileName().toString().startsWith(".staging-")) throw new IOException("Unsafe staging cleanup");
                try (java.util.stream.Stream<Path> paths = Files.walk(staging)) {
                    java.util.Iterator<Path> iterator = paths.sorted(java.util.Comparator.reverseOrder()).iterator();
                    while (iterator.hasNext()) Files.delete(iterator.next());
                }
            }
        }
    }

    static Path verifyCache(Path cache, UpdateManifest manifest, String key) throws IOException {
        Path image = cache.resolve("Myah Launcher");
        if (Files.isSymbolicLink(cache) || Files.isSymbolicLink(image) || Files.isSymbolicLink(image.resolve("bundle.json"))
                || Files.size(image.resolve("bundle.json")) > 1048576) throw new IOException("Invalid cached launcher image");
        LauncherIntegrity.verifyFile(cache.resolve("release.zip"), manifest.size, manifest.sha256);
        try (ZipFile archive = new ZipFile(cache.resolve("release.zip").toFile())) {
            ZipEntry entry = archive.getEntry("Myah Launcher/bundle.json");
            if (entry == null || entry.getSize() < 1 || entry.getSize() > 1048576) throw new IOException("Launcher bundle missing from archive");
            try (InputStream input = archive.getInputStream(entry)) {
                if (!Arrays.equals(readLimited(input, 1048576), Files.readAllBytes(image.resolve("bundle.json")))) {
                    throw new IOException("Cached launcher does not match signed archive");
                }
            }
        }
        if (!manifest.version.equals(LauncherIntegrity.verifyDirectory(image, key))) throw new IOException("Launcher version mismatch");
        Path executable = image.resolve("Myah Launcher.exe");
        if (!Files.isRegularFile(executable)) throw new IOException("Launcher executable missing");
        return executable;
    }

    static void extract(Path archive, Path staging) throws IOException {
        Set<String> names = new HashSet<String>(); long total = 0;
        try (ZipInputStream input = new ZipInputStream(Files.newInputStream(archive))) {
            for (ZipEntry entry; (entry = input.getNextEntry()) != null;) {
                String name = entry.getName();
                if (!name.startsWith("Myah Launcher/") || !names.add(name.toLowerCase(java.util.Locale.ROOT)) || names.size() > 10000) {
                    throw new IOException("Invalid launcher ZIP entry");
                }
                Path target = LauncherIntegrity.safePath(staging, name);
                if (entry.isDirectory()) { Files.createDirectories(target); continue; }
                Files.createDirectories(target.getParent());
                try (OutputStream output = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW)) {
                    byte[] buffer = new byte[65536];
                    for (int count; (count = input.read(buffer)) != -1;) {
                        total += count;
                        if (total > 536870912L) throw new IOException("Expanded launcher ZIP too large");
                        output.write(buffer, 0, count);
                    }
                }
            }
        }
    }

    private static UpdateManifest trusted(String body, String key) throws IOException {
        try {
            UpdateManifest manifest = UpdateManifest.parse(body);
            if (!"ML-DSA-65".equals(manifest.signatureAlgorithm) || !manifest.verifies(key)) throw new IOException("Launcher signature rejected");
            return manifest;
        } catch (RuntimeException invalid) { throw new IOException("Invalid launcher metadata", invalid); }
    }

    private static Path cachePath(Path root, UpdateManifest manifest) {
        return root.resolve("versions").resolve(manifest.version.substring(0, 6) + "-" + manifest.sha256.substring(0, 16));
    }

    private static void writeCurrent(Path root, Path cache) throws IOException {
        Path temporary = Files.createTempFile(root, "current-", ".tmp");
        try {
            Files.write(temporary, cache.getFileName().toString().getBytes(StandardCharsets.US_ASCII));
            try { Files.move(temporary, root.resolve("current"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (java.nio.file.AtomicMoveNotSupportedException unavailable) { Files.move(temporary, root.resolve("current"), StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temporary); }
    }

    private static String fetch(String url) throws IOException {
        HttpURLConnection connection = open(url);
        try (InputStream input = connection.getInputStream()) { return new String(readLimited(input, 32768), StandardCharsets.UTF_8); }
        finally { connection.disconnect(); }
    }

    private static void download(String url, Path target, long size) throws IOException {
        HttpURLConnection connection = open(url);
        try (InputStream input = connection.getInputStream(); OutputStream output = Files.newOutputStream(target)) {
            byte[] buffer = new byte[65536]; long total = 0;
            for (int count; (count = input.read(buffer)) != -1;) {
                total += count; if (total > size) throw new IOException("Launcher download exceeds signed size");
                output.write(buffer, 0, count);
            }
            if (total != size) throw new IOException("Launcher download truncated");
        } finally { connection.disconnect(); }
    }

    /**
     * GitHub serves release assets through redirects (latest → tagged asset → storage host). Follow at most
     * a few, and only over HTTPS to GitHub's own hosts; the signed size and SHA-256 still decide trust.
     */
    private static HttpURLConnection open(String url) throws IOException {
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            if (!allowedHost(url)) throw new IOException("Launcher updates require HTTPS from GitHub");
            HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
            TlsPolicy.configure(connection);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(10000); connection.setReadTimeout(30000);
            connection.setRequestProperty("User-Agent", "MyahBootstrap/261213");
            int status = connection.getResponseCode();
            if (status == 200) return connection;
            String location = connection.getHeaderField("Location");
            connection.disconnect();
            if (status < 300 || status > 399 || location == null) throw new IOException("Launcher update HTTP failure");
            url = new URL(new URL(url), location).toString();
        }
        throw new IOException("Too many launcher update redirects");
    }

    static boolean allowedHost(String url) {
        try {
            URL parsed = new URL(url);
            String host = parsed.getHost().toLowerCase(java.util.Locale.ROOT);
            return "https".equals(parsed.getProtocol()) && parsed.getUserInfo() == null
                && (parsed.getPort() == -1 || parsed.getPort() == 443)
                && ("github.com".equals(host) || host.endsWith(".githubusercontent.com"));
        } catch (java.net.MalformedURLException invalid) {
            return false;
        }
    }

    private static byte[] readLimited(InputStream input, int limit) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(); byte[] buffer = new byte[4096];
        for (int count; (count = input.read(buffer)) != -1;) {
            if (bytes.size() + count > limit) throw new IOException("Launcher metadata too large");
            bytes.write(buffer, 0, count);
        }
        return bytes.toByteArray();
    }
}
