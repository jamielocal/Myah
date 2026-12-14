package dev.myah.attach;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.myah.api.network.BundledCrypto;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.util.Base64;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public final class LauncherIntegrityTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void rejectsTamperedAssetsExtraLibrariesAndMetadata() throws Exception {
        Path root = temporary.newFolder().toPath();
        Files.write(root.resolve("Myah Launcher.exe"), "test-executable".getBytes(StandardCharsets.UTF_8));
        KeyPair pair = KeyPairGenerator.getInstance("ML-DSA-65", BundledCrypto.provider()).generateKeyPair();
        String pem = Base64.getEncoder().encodeToString(pair.getPublic().getEncoded());
        JsonObject file = new JsonObject(); file.addProperty("path", "Myah Launcher.exe");
        byte[] content = Files.readAllBytes(root.resolve("Myah Launcher.exe"));
        file.addProperty("size", content.length);
        StringBuilder hash = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(content)) hash.append(String.format("%02x", b & 255));
        file.addProperty("sha256", hash.toString());
        String canonical = "myah-launcher-bundle-v1\nML-DSA-65\n261206-main (beta)\nMyah Launcher.exe\n" + content.length + "\n" + hash + "\n";
        Signature signer = Signature.getInstance("ML-DSA-65", BundledCrypto.provider());
        signer.initSign(pair.getPrivate()); signer.update(canonical.getBytes(StandardCharsets.UTF_8));
        JsonObject bundle = new JsonObject(); bundle.addProperty("version", "261206-main (beta)");
        bundle.addProperty("signatureAlgorithm", "ML-DSA-65"); bundle.addProperty("signature", Base64.getEncoder().encodeToString(signer.sign()));
        JsonArray files = new JsonArray(); files.add(file); bundle.add("files", files);
        Files.write(root.resolve("bundle.json"), bundle.toString().getBytes(StandardCharsets.UTF_8));
        assertEquals("261206-main (beta)", LauncherIntegrity.verifyDirectory(root, pem));
        Files.write(root.resolve("unexpected.dll"), new byte[] {1}); rejects(root, pem);
        Files.delete(root.resolve("unexpected.dll"));
        content[0] ^= 1; Files.write(root.resolve("Myah Launcher.exe"), content); rejects(root, pem);
        content[0] ^= 1; Files.write(root.resolve("Myah Launcher.exe"), content);
        bundle.addProperty("version", "261207-main (beta)");
        Files.write(root.resolve("bundle.json"), bundle.toString().getBytes(StandardCharsets.UTF_8)); rejects(root, pem);
    }

    @Test public void rejectsTraversalAndWindowsPathAliases() throws Exception {
        Path root = temporary.newFolder().toPath();
        for (String path : new String[] {"../escape", "app/../escape", "/absolute", "C:/drive", "file:stream", "app/bad.", "app/bad ", "app/NUL.dll"}) {
            try { LauncherIntegrity.safePath(root, path); fail(path); }
            catch (IOException expected) { }
        }
    }

    private static void rejects(Path root, String key) throws Exception {
        try { LauncherIntegrity.verifyDirectory(root, key); fail("Untrusted launcher accepted"); }
        catch (IOException expected) { }
    }
}
