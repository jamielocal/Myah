package dev.myah.attach;

import java.lang.instrument.Instrumentation;
import java.lang.reflect.Proxy;
import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

public final class NativeAgentEntryTest {
    @Test public void runsFreshProbeRequestsFromAnIsolatedBootstrap() throws Exception {
        String previousReport = System.getProperty(LunarRuntimeProbe.REPORT_PROPERTY);
        try {
            Instrumentation instrumentation = (Instrumentation) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {Instrumentation.class}, (proxy, method, arguments) -> {
                    assertEquals("getAllLoadedClasses", method.getName());
                    return new Class<?>[] {String.class};
                });
            for (int attempt = 0; attempt < 2; attempt++) {
                String request = UUID.randomUUID().toString();
                LunarAgentEntry.agentmain(LunarRuntimeProbe.ARGUMENT + ":" + request, instrumentation);
                assertEquals(LunarRuntimeProbe.report(new Class<?>[] {String.class}),
                    AttachLauncher.completedProbeReport(request, System.getProperty(LunarRuntimeProbe.REPORT_PROPERTY), null));
            }
        } finally {
            if (previousReport == null) System.clearProperty(LunarRuntimeProbe.REPORT_PROPERTY);
            else System.setProperty(LunarRuntimeProbe.REPORT_PROPERTY, previousReport);
        }
    }
}
