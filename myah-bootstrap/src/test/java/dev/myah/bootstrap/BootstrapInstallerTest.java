package dev.myah.bootstrap;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.myah.api.network.BundledCrypto;
import dev.myah.update.UpdateManifest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.util.Base64;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public final class BootstrapInstallerTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void installsSignedArchivesAndOnlyFallsBackToVerifiedCaches() throws Exception {
        Path root = temporary.newFolder().toPath();
        KeyPair pair = KeyPairGenerator.getInstance("ML-DSA-65", BundledCrypto.provider()).generateKeyPair();
        String key = Base64.getEncoder().encodeToString(pair.getPublic().getEncoded());
        Path archive = temporary.newFile("launcher.zip").toPath();
        archive(archive, pair);
        String body = manifest(archive, pair);
        Path executable = BootstrapInstaller.install(root, archive, body, key);
        assertTrue(Files.isRegularFile(executable));
        assertEquals(executable, BootstrapInstaller.prepare(root, "http://offline.invalid/", key));
        Files.write(executable, "tampered-executable".getBytes(StandardCharsets.UTF_8));
        try { BootstrapInstaller.prepare(root, "http://offline.invalid/", key); fail("Tampered cache accepted"); }
        catch (IOException expected) { }
    }

    @Test public void rejectsZipEscapesWithoutChangingExistingInstalls() throws Exception {
        Path root = temporary.newFolder().toPath();
        Files.write(root.resolve("current"), "unchanged".getBytes(StandardCharsets.UTF_8));
        Path zip = temporary.newFile("escape.zip").toPath();
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("Myah Launcher/../../escape.exe")); out.write(1); out.closeEntry();
        }
        KeyPair pair = KeyPairGenerator.getInstance("ML-DSA-65", BundledCrypto.provider()).generateKeyPair();
        try { BootstrapInstaller.install(root, zip, manifest(zip, pair), Base64.getEncoder().encodeToString(pair.getPublic().getEncoded())); fail("Zip escape accepted"); }
        catch (IOException expected) { }
        assertEquals("unchanged", new String(Files.readAllBytes(root.resolve("current")), StandardCharsets.UTF_8));
        assertFalse(Files.exists(root.resolve("escape.exe")));
    }

    @Test public void followsDownloadsOnlyOverHttpsToGitHubHosts() {
        assertTrue(BootstrapInstaller.allowedHost(BootstrapInstaller.MANIFEST_URL));
        assertTrue(BootstrapInstaller.allowedHost("https://release-assets.githubusercontent.com/github-production-release-asset/1/x"));
        assertTrue(BootstrapInstaller.allowedHost("https://objects.githubusercontent.com/a/b"));
        assertFalse(BootstrapInstaller.allowedHost("http://github.com/jamielocal/Myah/releases/latest/download/launcher.json"));
        assertFalse(BootstrapInstaller.allowedHost("https://github.com.evil.example/launcher.json"));
        assertFalse(BootstrapInstaller.allowedHost("https://evilgithubusercontent.com/x"));
        assertFalse(BootstrapInstaller.allowedHost("https://user@github.com/x"));
        assertFalse(BootstrapInstaller.allowedHost("https://github.com:8443/x"));
        assertFalse(BootstrapInstaller.allowedHost("not a url"));
    }

    @Test public void rejectsInvalidSignaturesBeforeExtractingAnything() throws Exception {
        Path root = temporary.newFolder().toPath(); Path zip = temporary.newFile("signed.zip").toPath();
        KeyPair pair = KeyPairGenerator.getInstance("ML-DSA-65", BundledCrypto.provider()).generateKeyPair(); archive(zip, pair);
        KeyPair other = KeyPairGenerator.getInstance("ML-DSA-65", BundledCrypto.provider()).generateKeyPair();
        try { BootstrapInstaller.install(root, zip, manifest(zip, pair), Base64.getEncoder().encodeToString(other.getPublic().getEncoded())); fail("Wrong signing key accepted"); }
        catch (IOException expected) { }
        assertFalse(Files.exists(root.resolve("versions")));
    }

    private static String manifest(Path archive, KeyPair pair) throws Exception {
        JsonObject value = new JsonObject(); value.addProperty("version", "261206-main (beta)");
        value.addProperty("signatureAlgorithm", "ML-DSA-65"); value.addProperty("url", BootstrapInstaller.DOWNLOAD_URL);
        value.addProperty("size", Files.size(archive)); value.addProperty("sha256", hash(Files.readAllBytes(archive))); value.addProperty("signature", "eA==");
        value.addProperty("signature", sign(UpdateManifest.parse(value.toString()).canonical(), pair)); return value.toString();
    }

    private static void archive(Path archive, KeyPair pair) throws Exception {
        byte[] executable = "test-executable".getBytes(StandardCharsets.UTF_8);
        JsonObject entry = new JsonObject(); entry.addProperty("path", "Myah Launcher.exe"); entry.addProperty("size", executable.length); entry.addProperty("sha256", hash(executable));
        JsonArray files = new JsonArray(); files.add(entry);
        JsonObject bundle = new JsonObject(); bundle.addProperty("version", "261206-main (beta)"); bundle.addProperty("signatureAlgorithm", "ML-DSA-65"); bundle.add("files", files);
        bundle.addProperty("signature", sign("myah-launcher-bundle-v1\nML-DSA-65\n261206-main (beta)\nMyah Launcher.exe\n" + executable.length + "\n" + hash(executable) + "\n", pair));
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(archive))) {
            out.putNextEntry(new ZipEntry("Myah Launcher/Myah Launcher.exe")); out.write(executable); out.closeEntry();
            out.putNextEntry(new ZipEntry("Myah Launcher/bundle.json")); out.write(bundle.toString().getBytes(StandardCharsets.UTF_8)); out.closeEntry();
        }
    }

    private static String hash(byte[] value) throws Exception {
        StringBuilder result = new StringBuilder(); for (byte b : MessageDigest.getInstance("SHA-256").digest(value)) result.append(String.format("%02x", b & 255)); return result.toString();
    }
    private static String sign(String value, KeyPair pair) throws Exception {
        Signature signature = Signature.getInstance("ML-DSA-65", BundledCrypto.provider()); signature.initSign(pair.getPrivate()); signature.update(value.getBytes(StandardCharsets.UTF_8)); return Base64.getEncoder().encodeToString(signature.sign());
    }
}
