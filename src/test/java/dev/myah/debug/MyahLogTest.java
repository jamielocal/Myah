package dev.myah.debug;

import dev.myah.config.MyahConfig;
import org.junit.Test;
import static org.junit.Assert.*;

public final class MyahLogTest {
    @Test public void enablesFailureDiagnosticsWithoutTurningOnDebugHud() {
        MyahConfig config = new MyahConfig();
        config.developer.debug = false;
        assertTrue(MyahLog.enableFailureDebug(config));
        assertTrue(config.developer.debug);
        assertFalse(config.developer.debugHud);
        assertFalse(MyahLog.enableFailureDebug(config));
    }
}
