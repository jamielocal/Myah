package dev.myah.api.network;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.Security;
import java.util.concurrent.TimeUnit;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class CryptoPolicyTest {
    @Test public void enablesAes256BeforeCryptographyInitialization() throws Exception {
        runProbe("cold");
    }

    @Test public void recoversWhenLimitedPolicyWasAlreadyInitialized() throws Exception {
        runProbe("warm");
    }

    @Test public void reportsUnavailableWithoutCrashingWhenBothAttemptsAreDenied() throws Exception {
        runProbe("blocked");
    }

    private void runProbe(String mode) throws Exception {
        String java = new File(System.getProperty("java.home"), "bin/java").getAbsolutePath();
        String classpath = new File(CryptoPolicy.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getPath()
            + File.pathSeparator + new File(Probe.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getPath();
        Path output = Files.createTempFile("myah-crypto-test", ".log");
        try {
            Process child = new ProcessBuilder(java, "-cp", classpath, Probe.class.getName(), mode)
                .redirectErrorStream(true).redirectOutput(output.toFile()).start();
            boolean completed = child.waitFor(30, TimeUnit.SECONDS);
            if (!completed) {
                child.destroyForcibly();
                child.waitFor();
            }
            assertTrue("Crypto probe timed out", completed);
            assertEquals(new String(Files.readAllBytes(output), StandardCharsets.UTF_8), 0, child.exitValue());
        } finally {
            Files.deleteIfExists(output);
        }
    }

    public static final class Probe {
        public static void main(String[] args) throws Exception {
            Security.setProperty("crypto.policy", "limited");
            if (!"cold".equals(args[0]) && Cipher.getMaxAllowedKeyLength("AES") != 128) {
                throw new AssertionError("Probe must start with restricted AES");
            }
            if ("blocked".equals(args[0])) {
                System.setSecurityManager(new SecurityManager() {
                    @Override public void checkPermission(java.security.Permission permission) {
                        if ("setProperty.crypto.policy".equals(permission.getName())
                            || permission instanceof java.lang.reflect.ReflectPermission) {
                            throw new SecurityException("Denied by crypto probe");
                        }
                    }
                });
                if (CryptoPolicy.initialize()) {
                    throw new AssertionError("Unavailable crypto must trigger the runtime prompt");
                }
                return;
            }
            if (!CryptoPolicy.initialize()) {
                throw new AssertionError("AES-256 compatibility failed");
            }
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(new byte[32], "AES"));
            cipher.doFinal(new byte[16]);
        }
    }
}
