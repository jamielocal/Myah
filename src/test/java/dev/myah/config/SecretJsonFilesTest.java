package dev.myah.config;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import javax.crypto.spec.SecretKeySpec;
import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public final class SecretJsonFilesTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    @Test public void authenticatesCiphertextAndBindsItToItsStore() throws Exception {
        SecretKeySpec key = new SecretKeySpec(new byte[32], "AES");
        byte[] clear = "test-only-token".getBytes(StandardCharsets.UTF_8);
        byte[] sealed = SecretJsonFiles.encrypt(key, clear, "credentials.json");
        assertArrayEquals(clear, SecretJsonFiles.decrypt(key, sealed, "credentials.json"));
        assertFalse(Arrays.equals(sealed, SecretJsonFiles.encrypt(key, clear, "credentials.json")));
        try {
            SecretJsonFiles.decrypt(key, sealed, "accounts.json");
            fail("Store swapping must fail authentication");
        } catch (java.security.GeneralSecurityException expected) { }
        sealed[sealed.length - 1] ^= 1;
        try {
            SecretJsonFiles.decrypt(key, sealed, "credentials.json");
            fail("Tampering must fail authentication");
        } catch (java.security.GeneralSecurityException expected) { }
    }

    @Test public void migratesLegacyCredentialsUsingTheWindowsUserKey() throws Exception {
        org.junit.Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
        Path legacy = folder.newFolder().toPath().resolve("credentials.json");
        CredentialsFile source = new CredentialsFile();
        CredentialRecord token = new CredentialRecord(); token.value = "test-only-token";
        source.providers.put("test", token); JsonFiles.writeAtomically(legacy, source);
        assertEquals(token.value, SecretJsonFiles.read(legacy, CredentialsFile.class, null).providers.get("test").value);
        SecretJsonFiles.write(legacy, source);
        assertFalse(Files.exists(legacy));
        assertFalse(new String(Files.readAllBytes(SecretJsonFiles.encryptedPath(legacy)), StandardCharsets.US_ASCII).contains(token.value));
        assertEquals(token.value, SecretJsonFiles.read(legacy, CredentialsFile.class, null).providers.get("test").value);
        assertTrue(Files.exists(legacy.resolveSibling("secrets.key.dpapi")));
    }

    @Test public void aLockedStoreNeverOverwritesUndecryptableCredentials() throws Exception {
        Path directory = folder.newFolder().toPath();
        Path encrypted = directory.resolve("myah/credentials.json.enc");
        Files.createDirectories(encrypted.getParent());
        byte[] damaged = "damaged encrypted file".getBytes(StandardCharsets.US_ASCII);
        Files.write(encrypted, damaged);
        dev.myah.core.TaskExecutor executor = new dev.myah.core.TaskExecutor();
        try {
            CredentialsStore store = new CredentialsStore(directory.toFile(), executor);
            store.load(); store.setSecret("test", "replacement-token");
            assertArrayEquals(damaged, Files.readAllBytes(encrypted));
            assertFalse(Files.exists(directory.resolve("myah/credentials.json")));
            assertEquals(0, executor.queuedTasks());
        } finally { executor.shutdown(); }
    }
}
