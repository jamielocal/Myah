package dev.myah.attach;

import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import net.minecraft.launchwrapper.LaunchClassLoader;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ForgeLoadingTest {
    @Test public void addsTheJarToForgesTransformingLoader() throws Exception {
        Path jar = Files.createTempFile("myah-forge-loader", ".jar");
        try (LaunchClassLoader loader = new LaunchClassLoader(new URL[0])) {
            try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar))) {
                output.putNextEntry(new JarEntry("myah-forge-probe.txt"));
                output.write(1);
                output.closeEntry();
            }
            assertNull(loader.getResource("myah-forge-probe.txt"));
            RuntimeAgent.addForgeJar(loader, jar);
            assertTrue(loader.getSources().contains(jar.toUri().toURL()));
            assertNotNull(loader.getResource("myah-forge-probe.txt"));
        } finally {
            Files.deleteIfExists(jar);
        }
    }

    @Test(expected = IllegalArgumentException.class) public void rejectsAnOrdinaryJavaClassLoader() throws Exception {
        RuntimeAgent.addForgeJar(getClass().getClassLoader(), java.nio.file.Paths.get("unused.jar"));
    }

    @Test public void makesJarResourcesAvailableThroughAnIchorStyleLoader() throws Exception {
        Path jar = Files.createTempFile("myah-ichor-loader", ".jar");
        try (com.moonsworth.lunar.ichor.TestClassLoader loader = new com.moonsworth.lunar.ichor.TestClassLoader()) {
            try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar))) {
                output.putNextEntry(new JarEntry("myah-lunar-probe.txt"));
                output.write(42);
                output.closeEntry();
            }
            assertNull(loader.getResource("myah-lunar-probe.txt"));
            RuntimeAgent.addForgeJar(loader, jar);
            try (java.io.InputStream resource = loader.getResourceAsStream("myah-lunar-probe.txt")) {
                assertNotNull(resource);
                assertEquals(42, resource.read());
            }
        } finally {
            Files.deleteIfExists(jar);
        }
    }

    @Test(expected = IllegalArgumentException.class) public void rejectsAnUnrelatedPublicUrlLoader() throws Exception {
        try (LunarRuntimeProbeTest.PublicLoader loader = new LunarRuntimeProbeTest.PublicLoader()) {
            RuntimeAgent.addForgeJar(loader, java.nio.file.Paths.get("unused.jar"));
        }
    }

    @Test public void acceptsTheGenesisLoaderThroughItsIchorInterface() throws Exception {
        try (com.moonsworth.lunar.genesis.TestClassLoader loader = new com.moonsworth.lunar.genesis.TestClassLoader()) {
            assertTrue(RuntimeAgent.isIchorLoader(loader));
        }
    }
}
