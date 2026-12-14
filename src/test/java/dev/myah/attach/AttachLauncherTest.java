package dev.myah.attach;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.Test;
import static org.junit.Assert.*;

public final class AttachLauncherTest {
    @Test public void acceptsOnlyMyahJarsWithRuntimeEntryPoint() throws Exception {
        Path file = Files.createTempFile("myah-attach", ".jar");
        try {
            try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(file))) {
                jar.putNextEntry(new JarEntry("mcmod.info"));
                jar.closeEntry();
            }
            try {
                AttachLauncher.validateMod(file.toString());
                fail("An older mod jar must be rejected before attaching");
            } catch (IllegalArgumentException expected) { }
            try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(file))) {
                jar.putNextEntry(new JarEntry("mcmod.info"));
                jar.closeEntry();
                jar.putNextEntry(new JarEntry("dev/myah/core/RuntimeBootstrap.class"));
                jar.closeEntry();
            }
            assertEquals(file.toRealPath(), AttachLauncher.validateMod(file.toString()));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test public void rejectsOtherRunningJavaApplications() {
        try {
            RuntimeAgent.findCompatibility(new Class<?>[] {String.class, Object.class});
            fail("A non-OneClient process must be rejected");
        } catch (IllegalStateException expected) { }
    }

    @Test public void cachesDistinctBuildsWithoutHoldingTheBuildOutput() throws Exception {
        Path directory = Files.createTempDirectory("myah-cache-test");
        Path source = directory.resolve("release.jar");
        Path cache = directory.resolve("cache");
        Path first = null;
        Path second = null;
        try {
            Files.write(source, new byte[] {1, 2, 3});
            first = RuntimeAgent.cacheMod(source, cache);
            assertEquals(first, RuntimeAgent.cacheMod(source, cache));
            Files.write(source, new byte[] {4, 5, 6});
            second = RuntimeAgent.cacheMod(source, cache);
            assertNotEquals(first, second);
            assertArrayEquals(new byte[] {1, 2, 3}, Files.readAllBytes(first));
            assertArrayEquals(new byte[] {4, 5, 6}, Files.readAllBytes(second));
        } finally {
            if (first != null) { Files.deleteIfExists(first); }
            if (second != null) { Files.deleteIfExists(second); }
            Files.deleteIfExists(source);
            Files.deleteIfExists(cache);
            Files.deleteIfExists(directory);
        }
    }

    @Test public void acceptsARunningGameWithoutForgeStartupLifecycleFlags() throws Exception {
        assertTrue(RuntimeAgent.hasSingleton(RunningGame.class));
    }

    @Test public void waitsUntilTheGameInstanceExists() throws Exception {
        assertFalse(RuntimeAgent.hasSingleton(StartingGame.class));
    }

    private static final class RunningGame {
        private static final RunningGame instance = new RunningGame();
    }

    private static final class StartingGame {
        private static StartingGame instance;
    }

    @Test public void tellsUserToRestartAfterAnEarlierFailure() {
        try {
            AttachLauncher.checkPreviousInitialization("failed");
            fail("An earlier failure can leave stale Myah classes in the process");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("restart Minecraft"));
        }
    }

    @Test public void allowsAnUnattemptedOrNonfailedInitialization() {
        AttachLauncher.checkPreviousInitialization(null);
        AttachLauncher.checkPreviousInitialization("waiting");
        AttachLauncher.checkPreviousInitialization("ready");
        AttachLauncher.checkPreviousInitialization("restart-required");
    }

    @Test public void trustsTheAgentStatusOverAMisreportedJava8LoadError() {
        assertTrue(AttachLauncher.acceptsMisreportedLoad("waiting"));
        assertTrue(AttachLauncher.acceptsMisreportedLoad("ready"));
        assertTrue(AttachLauncher.acceptsMisreportedLoad("failed"));
        assertFalse("No status means the agent never ran", AttachLauncher.acceptsMisreportedLoad(null));
    }

    @Test public void requiresARestartInsteadOfClaimingToReplaceLoadedClasses() {
        assertEquals("restart-required", RuntimeAgent.existingBuildStatus("new.jar", "old.jar"));
        assertEquals("restart-required", RuntimeAgent.existingBuildStatus("new.jar", null));
        assertEquals("ready", RuntimeAgent.existingBuildStatus("same.jar", "same.jar"));
    }
}
