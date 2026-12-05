package dev.myah.attach;

import java.lang.instrument.Instrumentation;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import org.junit.Test;
import static org.junit.Assert.*;

public final class LunarRuntimeProbeTest {
    private static int initializations;

    @Test public void reportsMissingCapabilitiesWithoutReadingValuesOrInitializingClasses() {
        String report = LunarRuntimeProbe.report(new Class<?>[] {SensitiveGame.class, String.class});
        assertTrue(report.contains("Ichor classes: not loaded"));
        assertTrue(report.contains("Named Minecraft class: not loaded"));
        assertTrue(report.contains("net.minecraftforge.fml.common.Loader: not loaded"));
        assertFalse(report.contains("private-token"));
        assertEquals("getMinecraft", LunarRuntimeProbe.entryPoints(SensitiveGame.class));
        assertEquals(0, initializations);
    }

    @Test public void requiresAPublicInstanceJarLoadingMethod() throws Exception {
        try (URLClassLoader protectedLoader = new URLClassLoader(new URL[0]);
             PublicLoader publicLoader = new PublicLoader()) {
            assertFalse(LunarRuntimeProbe.hasPublicAddUrl(protectedLoader));
            assertTrue(LunarRuntimeProbe.hasPublicAddUrl(publicLoader));
            assertFalse(LunarRuntimeProbe.hasPublicAddUrl(new WrongLoader()));
            assertFalse(LunarRuntimeProbe.hasPublicAddUrl(null));
        }
    }

    @Test public void probeOnlySnapshotsLoadedClassesAndDoesNotChangeInitializationStatus() throws Exception {
        String previousStatus = System.getProperty("myah.attach.status");
        String previousReport = System.getProperty(LunarRuntimeProbe.REPORT_PROPERTY);
        try {
            System.setProperty("myah.attach.status", "failed");
            System.setProperty(LunarRuntimeProbe.REPORT_PROPERTY, "stale report");
            Instrumentation instrumentation = (Instrumentation) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {Instrumentation.class}, (proxy, method, arguments) -> {
                    assertEquals("getAllLoadedClasses", method.getName());
                    return new Class<?>[] {String.class};
                });
            String request = java.util.UUID.randomUUID().toString();
            RuntimeAgent.agentmain(LunarRuntimeProbe.ARGUMENT + ":" + request, instrumentation);
            assertEquals("failed", System.getProperty("myah.attach.status"));
            assertEquals(request + "\n" + LunarRuntimeProbe.report(new Class<?>[] {String.class}),
                System.getProperty(LunarRuntimeProbe.REPORT_PROPERTY));
        } finally {
            restore("myah.attach.status", previousStatus);
            restore(LunarRuntimeProbe.REPORT_PROPERTY, previousReport);
        }
    }

    @Test public void acceptsOnlyTheReportProducedByThisAttachRequest() {
        RuntimeException failure = new RuntimeException("simulated transport failure");
        assertEquals("completed report", AttachLauncher.completedProbeReport("new", "new\ncompleted report", failure));
        for (String value : new String[] {null, "old\nstale report", "new\n"}) {
            try {
                AttachLauncher.completedProbeReport("new", value, failure);
                fail("Missing or stale reports must not hide attach failures");
            } catch (IllegalStateException expected) {
                assertSame(failure, expected.getCause());
            }
        }
    }

    private static void restore(String key, String value) {
        if (value == null) System.clearProperty(key);
        else System.setProperty(key, value);
    }

    private static final class SensitiveGame {
        static { initializations++; }
        private static final String session = "private-token";
        public static SensitiveGame getMinecraft() { throw new AssertionError("Must not invoke the game"); }
    }

    public static final class PublicLoader extends URLClassLoader {
        public PublicLoader() { super(new URL[0]); }
        @Override public void addURL(URL url) { throw new AssertionError("Must not change the loader"); }
    }

    public static final class WrongLoader extends ClassLoader {
        public static void addURL(URL url) { throw new AssertionError("Must not change the loader"); }
    }
}
