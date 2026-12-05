package dev.myah.core;

import java.io.File;
import java.net.URL;
import org.junit.Test;
import static org.junit.Assert.*;

public final class RuntimeBootstrapTest {
    @Test public void resolvesFileLocationsWithSpaces() throws Exception {
        File jar = new File("build/Myah release (beta).jar").getAbsoluteFile();
        assertEquals(jar, RuntimeBootstrap.resourceJar(jar.toURI().toURL()));
    }

    @Test public void resolvesNativeForgeJarLocationsWithoutOpeningTheArchive() throws Exception {
        File jar = new File("build/Myah release (beta).jar").getAbsoluteFile();
        assertEquals(jar, RuntimeBootstrap.resourceJar(new URL("jar:" + jar.toURI().toURL() + "!/")));
    }

    @Test public void givesLunarForgeEventRegistrationsAModOwner() throws Exception {
        try (com.moonsworth.lunar.ichor.TestClassLoader loader = new com.moonsworth.lunar.ichor.TestClassLoader()) {
            assertTrue(RuntimeBootstrap.usesNativeForge(loader));
            assertFalse(RuntimeBootstrap.usesNativeForge(getClass().getClassLoader()));
        }
        try (com.moonsworth.lunar.genesis.TestClassLoader loader = new com.moonsworth.lunar.genesis.TestClassLoader()) {
            assertTrue(RuntimeBootstrap.usesNativeForge(loader));
        }
    }
}
