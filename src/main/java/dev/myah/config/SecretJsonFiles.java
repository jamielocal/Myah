package dev.myah.config;

import com.sun.jna.platform.win32.Crypt32Util;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** AES-256-GCM secret files; Windows DPAPI protects the shared per-installation master key. */
final class SecretJsonFiles {
    private static final String FORMAT = "myah-aes256-gcm-v1\n";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Map<Path, SecretKey> KEYS = new HashMap<Path, SecretKey>();

    private SecretJsonFiles() { }

    static <T> T read(Path legacy, Class<T> type, T fallback) throws IOException, GeneralSecurityException {
        Path encrypted = encryptedPath(legacy);
        if (Files.exists(encrypted)) {
            String envelope = new String(Files.readAllBytes(encrypted), StandardCharsets.US_ASCII);
            if (!envelope.startsWith(FORMAT)) throw new IOException("Unknown encrypted secret file format");
            byte[] clear = decrypt(key(legacy), Base64.getDecoder().decode(envelope.substring(FORMAT.length()).trim()), legacy.getFileName().toString());
            try {
                T value = JsonFiles.GSON.fromJson(new String(clear, StandardCharsets.UTF_8), type);
                if (value == null) throw new IOException("Empty encrypted secret file");
                return value;
            } finally { Arrays.fill(clear, (byte) 0); }
        }
        if (!Files.exists(legacy)) return fallback;
        // Parse strictly: a damaged legacy file must never be replaced by empty encrypted defaults.
        T value = JsonFiles.GSON.fromJson(new String(Files.readAllBytes(legacy), StandardCharsets.UTF_8), type);
        if (value == null) throw new IOException("Empty legacy secret file");
        return value;
    }

    static void write(Path legacy, Object value) throws IOException, GeneralSecurityException {
        SecretKey key = key(legacy);
        byte[] clear = JsonFiles.GSON.toJson(value).getBytes(StandardCharsets.UTF_8);
        byte[] sealed;
        try { sealed = encrypt(key, clear, legacy.getFileName().toString()); }
        finally { Arrays.fill(clear, (byte) 0); }
        Path encrypted = encryptedPath(legacy);
        Path temporary = Files.createTempFile(legacy.getParent(), "myah-secrets-", ".tmp");
        try {
            Files.write(temporary, (FORMAT + Base64.getEncoder().encodeToString(sealed)).getBytes(StandardCharsets.US_ASCII));
            move(temporary, encrypted);
            Files.deleteIfExists(legacy);
        } finally { Files.deleteIfExists(temporary); }
    }

    static Path encryptedPath(Path legacy) { return legacy.resolveSibling(legacy.getFileName() + ".enc"); }

    private static synchronized SecretKey key(Path file) throws IOException, GeneralSecurityException {
        Path directory = file.toAbsolutePath().normalize().getParent();
        SecretKey cached = KEYS.get(directory);
        if (cached != null) return cached;
        Files.createDirectories(directory);
        byte[] clear;
        if (System.getProperty("os.name", "").startsWith("Windows")) {
            try (java.nio.channels.FileChannel channel = java.nio.channels.FileChannel.open(directory.resolve("secrets.key.lock"),
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE);
                 java.nio.channels.FileLock ignored = channel.lock()) {
                Path wrapped = directory.resolve("secrets.key.dpapi");
                if (Files.exists(wrapped)) {
                    clear = Crypt32Util.cryptUnprotectData(Files.readAllBytes(wrapped), 1);
                } else {
                    // Losing this key must never silently create a replacement for existing ciphertext.
                    if (Files.exists(directory.resolve("credentials.json.enc")) || Files.exists(directory.resolve("accounts.json.enc"))) {
                        throw new IOException("Secret encryption key is missing; restore the original key");
                    }
                    clear = new byte[32]; RANDOM.nextBytes(clear);
                    Path temporary = Files.createTempFile(directory, "myah-key-", ".tmp");
                    try { Files.write(temporary, Crypt32Util.cryptProtectData(clear, 1)); move(temporary, wrapped); }
                    finally { Files.deleteIfExists(temporary); }
                }
            }
        } else {
            String configured = System.getenv("MYAH_SECRET_KEY_FILE");
            if (configured == null || configured.isEmpty()) throw new IOException("Set MYAH_SECRET_KEY_FILE to a private 32-byte encryption key file");
            Path keyFile = java.nio.file.Paths.get(configured);
            for (java.nio.file.attribute.PosixFilePermission permission : Files.getPosixFilePermissions(keyFile)) {
                if (permission.name().startsWith("GROUP_") || permission.name().startsWith("OTHERS_")) throw new IOException("Secret key file permissions are too broad");
            }
            clear = Files.readAllBytes(keyFile);
        }
        try {
            if (clear.length != 32) throw new GeneralSecurityException("Secret encryption requires a 256-bit key");
            SecretKey result = new SecretKeySpec(clear, "AES"); KEYS.put(directory, result); return result;
        } finally { Arrays.fill(clear, (byte) 0); }
    }

    static byte[] encrypt(SecretKey key, byte[] clear, String context) throws GeneralSecurityException {
        byte[] nonce = new byte[12]; RANDOM.nextBytes(nonce);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
        cipher.updateAAD((FORMAT + context).getBytes(StandardCharsets.UTF_8));
        byte[] ciphertext = cipher.doFinal(clear);
        byte[] result = Arrays.copyOf(nonce, nonce.length + ciphertext.length);
        System.arraycopy(ciphertext, 0, result, nonce.length, ciphertext.length);
        return result;
    }

    static byte[] decrypt(SecretKey key, byte[] sealed, String context) throws GeneralSecurityException {
        if (sealed.length < 28) throw new GeneralSecurityException("Truncated encrypted secret file");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, Arrays.copyOf(sealed, 12)));
        cipher.updateAAD((FORMAT + context).getBytes(StandardCharsets.UTF_8));
        return cipher.doFinal(sealed, 12, sealed.length - 12);
    }

    private static void move(Path source, Path target) throws IOException {
        try { Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
        catch (java.nio.file.AtomicMoveNotSupportedException unavailable) { Files.move(source, target, StandardCopyOption.REPLACE_EXISTING); }
    }
}
