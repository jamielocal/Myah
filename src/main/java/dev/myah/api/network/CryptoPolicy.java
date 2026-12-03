package dev.myah.api.network;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.security.Security;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Initializes cryptography before Myah creates any TLS contexts. */
public final class CryptoPolicy {
    private static final boolean AES_256_AVAILABLE = enable();

    private CryptoPolicy() { }

    public static boolean initialize() {
        return AES_256_AVAILABLE;
    }

    private static boolean enable() {
        try {
            Security.setProperty("crypto.policy", "unlimited");
        } catch (RuntimeException failure) {
            report("Could not set unlimited crypto policy", failure);
        }
        try {
            if (Cipher.getMaxAllowedKeyLength("AES") >= 256) {
                return true;
            }
            // Older Java 8 runtimes ignore crypto.policy; use their JCE fallback.
            Field restricted = Class.forName("javax.crypto.JceSecurity").getDeclaredField("isRestricted");
            restricted.setAccessible(true);
            if (Modifier.isFinal(restricted.getModifiers())) {
                Field modifiers = Field.class.getDeclaredField("modifiers");
                modifiers.setAccessible(true);
                modifiers.setInt(restricted, restricted.getModifiers() & ~Modifier.FINAL);
            }
            restricted.set(null, Boolean.FALSE);
            // getMaxAllowedKeyLength can still report the cached jurisdiction policy.
            // Verify that the provider actually accepts a 256-bit key after the fallback.
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(new byte[32], "AES"),
                new IvParameterSpec(new byte[16]));
            System.out.println("[Myah] Enabled AES-256 using legacy JCE compatibility.");
            return true;
        } catch (Exception | LinkageError failure) {
            report("Could not enable AES-256 compatibility", failure);
        }
        return false;
    }

    private static void report(String message, Throwable failure) {
        System.err.println("[Myah] " + message + " (" + failure.getClass().getSimpleName() + ")");
    }
}
