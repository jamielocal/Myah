package dev.myah.attach;

import java.lang.instrument.Instrumentation;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.net.URLClassLoader;

/** Reloads only the small attach bootstrap between native requests, never initialized game classes. */
public final class LunarAgentEntry {
    private LunarAgentEntry() { }

    public static synchronized void agentmain(String argument, Instrumentation instrumentation) throws Exception {
        URL source = LunarAgentEntry.class.getProtectionDomain().getCodeSource().getLocation();
        String prefix = "myah:source:";
        if (argument != null && argument.startsWith(prefix)) {
            int separator = argument.indexOf(':', prefix.length());
            int length = Integer.parseInt(argument.substring(prefix.length(), separator));
            if (length <= 0 || length > 32768 || length > argument.length() - separator - 1) {
                throw new IllegalArgumentException("Invalid native bootstrap source");
            }
            source = new java.io.File(argument.substring(separator + 1, separator + 1 + length)).toURI().toURL();
            argument = argument.substring(separator + 1 + length);
        }
        try (URLClassLoader loader = new URLClassLoader(new URL[] {source}, Instrumentation.class.getClassLoader())) {
            try {
                Class.forName("dev.myah.attach.RuntimeAgent", true, loader)
                    .getMethod("agentmain", String.class, Instrumentation.class).invoke(null, argument, instrumentation);
            } catch (InvocationTargetException failure) {
                Throwable cause = failure.getCause();
                if (cause instanceof Error) throw (Error) cause;
                if (cause instanceof Exception) throw (Exception) cause;
                throw new IllegalStateException("Native agent bootstrap failed");
            }
        }
    }
}
