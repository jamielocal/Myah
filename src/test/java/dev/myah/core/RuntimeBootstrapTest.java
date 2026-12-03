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
}
