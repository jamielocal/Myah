package dev.myah.debug;

import java.io.IOException;
import java.util.concurrent.CompletionException;
import org.junit.Test;
import static org.junit.Assert.*;

public final class MyahLogTest {
    @Test public void reportsFailureTypeAndStatusWithoutLeakingExceptionMessages() {
        Throwable failure = new CompletionException(new IOException("HTTP 503 authorization=secret body=private"));
        assertEquals("IOException HTTP 503", MyahLog.failureDetail(failure));
        assertEquals("Unknown error", MyahLog.failureDetail(null));
        assertEquals("IllegalStateException", MyahLog.failureDetail(new IllegalStateException("private")));
    }
}
