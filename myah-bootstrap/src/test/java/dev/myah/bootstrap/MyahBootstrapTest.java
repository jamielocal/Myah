package dev.myah.bootstrap;

import java.net.URL;
import org.junit.Test;
import static org.junit.Assert.*;

public final class MyahBootstrapTest {
    @Test public void resolvesForgeClassEntryLocationsToTheModJar() throws Exception {
        URL forge = new URL("jar:file:/C:/Users/x/mods/myah-bootstrap%20(beta).jar!/dev/myah/bootstrap/MyahBootstrap.class");
        assertEquals(new URL("file:/C:/Users/x/mods/myah-bootstrap%20(beta).jar"), MyahBootstrap.jarFile(forge));
    }

    @Test public void keepsPlainJarLocations() throws Exception {
        URL plain = new URL("file:/C:/Users/x/mods/myah-bootstrap.jar");
        assertSame(plain, MyahBootstrap.jarFile(plain));
    }

    @Test public void loadsInstallerInIsolationFromForgeClassEntryLocation() throws Exception {
        java.nio.file.Path jar = java.nio.file.Files.createTempFile("bootstrap (test)", ".jar");
        String entry = "dev/myah/bootstrap/BootstrapInstaller.class";
        try {
            try (java.util.jar.JarOutputStream output = new java.util.jar.JarOutputStream(java.nio.file.Files.newOutputStream(jar));
                 java.io.InputStream input = BootstrapInstaller.class.getResourceAsStream("/" + entry)) {
                output.putNextEntry(new java.util.jar.JarEntry(entry));
                byte[] buffer = new byte[4096];
                for (int count; (count = input.read(buffer)) != -1;) output.write(buffer, 0, count);
                output.closeEntry();
            }
            URL forge = new URL("jar:" + jar.toUri().toURL() + "!/" + entry);
            try (java.net.URLClassLoader isolated = new java.net.URLClassLoader(new URL[] {MyahBootstrap.jarFile(forge)},
                    ClassLoader.getSystemClassLoader().getParent())) {
                Class<?> installer = Class.forName("dev.myah.bootstrap.BootstrapInstaller", true, isolated);
                assertSame(isolated, installer.getClassLoader());
                assertNotNull(installer.getMethod("prepare", java.nio.file.Path.class, String.class));
            }
        } finally {
            java.nio.file.Files.deleteIfExists(jar);
        }
    }
}
