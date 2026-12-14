package dev.myah.attach;

import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.jar.JarFile;

/** Standard JDK attach entry point for supported Minecraft 1.8.9 clients. */
public final class AttachLauncher {
    private AttachLauncher() { }

    public static void main(String[] arguments) throws Exception {
        if (arguments.length != 2 || !arguments[0].matches("[1-9][0-9]*")) {
            throw new IllegalArgumentException("Usage: java -jar <agent.jar> <Minecraft PID> <myah.jar>");
        }
        if (!loadInto(arguments[0], validateMod(arguments[1]))) {
            throw new IllegalStateException("The client is still starting; retry after its main menu appears");
        }
        System.out.println("Myah runtime initialization completed. Open it with your configured GUI key (default I) or /myah gui.");
    }

    static boolean loadInto(String processId, Path mod) throws Exception {
        File agent = new File(AttachLauncher.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Class<?> virtualMachine = Class.forName("com.sun.tools.attach.VirtualMachine");
        Object target = attach(virtualMachine, processId);
        try {
            java.lang.reflect.Method properties = virtualMachine.getMethod("getSystemProperties");
            String before = readStatus(properties, target);
            checkPreviousInitialization(before);
            Throwable loadFailure = null;
            try {
                virtualMachine.getMethod("loadAgent", String.class, String.class)
                    .invoke(target, agent.getAbsolutePath(), mod.toString());
            } catch (InvocationTargetException failure) {
                // The packaged Java 17 attach client misreports a Java 8 target's successful agent run
                // (Forge 1.8.9, OneClient); the status the agent itself set is authoritative.
                loadFailure = failure.getCause();
            }
            String status = readStatus(properties, target);
            if (loadFailure != null && !acceptsMisreportedLoad(status)) {
                throw new IllegalStateException("Myah could not initialize (" + loadFailure.getClass().getSimpleName()
                    + "); check the client's [MYAH ATTACH] log entries.", loadFailure);
            }
            checkPreviousInitialization(status);
            if ("unsupported-lunar".equals(status)) {
                throw new IllegalArgumentException("This Lunar runtime has no loaded Forge layer. Myah's experimental runtime path requires Lunar 1.8.9 with the Forge loader; standard Lunar needs an event compatibility bridge.");
            }
            if ("restart-required".equals(status)) {
                throw new IllegalArgumentException("Myah classes are already loaded and cannot be replaced. Save and restart Minecraft, then run this command again.");
            }
            return "ready".equals(status);
        } catch (InvocationTargetException failure) {
            throw new IllegalStateException("Myah could not initialize; check the client's [MYAH ATTACH] log entries.", failure.getCause());
        } finally {
            virtualMachine.getMethod("detach").invoke(target);
        }
    }

    private static String readStatus(java.lang.reflect.Method getter, Object target) throws Exception {
        java.util.Properties properties = (java.util.Properties) getter.invoke(target);
        return properties.getProperty("myah.attach.status");
    }

    static String probeLunar(String processId) throws Exception {
        File agent = new File(AttachLauncher.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Class<?> virtualMachine = Class.forName("com.sun.tools.attach.VirtualMachine");
        Object target = attach(virtualMachine, processId);
        try {
            String request = java.util.UUID.randomUUID().toString();
            Throwable loadFailure = null;
            try {
                virtualMachine.getMethod("loadAgent", String.class, String.class)
                    .invoke(target, agent.getAbsolutePath(), LunarRuntimeProbe.ARGUMENT + ":" + request);
            } catch (InvocationTargetException failure) {
                // Newer JDK attach clients can report an error after a Java 8 target ran the agent.
                loadFailure = failure.getCause();
            }
            java.util.Properties properties = (java.util.Properties) virtualMachine.getMethod("getSystemProperties").invoke(target);
            return completedProbeReport(request, properties.getProperty(LunarRuntimeProbe.REPORT_PROPERTY), loadFailure);
        } catch (InvocationTargetException failure) {
            throw new IllegalStateException("Lunar runtime probe could not run", failure.getCause());
        } finally {
            virtualMachine.getMethod("detach").invoke(target);
        }
    }

    static String completedProbeReport(String request, String value, Throwable loadFailure) {
        String prefix = request + "\n";
        if (value == null || !value.startsWith(prefix) || value.length() == prefix.length()) {
            throw new IllegalStateException("Lunar probe returned no report for this request", loadFailure);
        }
        return value.substring(prefix.length());
    }

    private static Object attach(Class<?> virtualMachine, String processId) throws Exception {
        try {
            return virtualMachine.getMethod("attach", String.class).invoke(null, processId);
        } catch (InvocationTargetException failure) {
            if (failure.getCause() != null
                && "com.sun.tools.attach.AttachNotSupportedException".equals(failure.getCause().getClass().getName())) {
                throw new IllegalArgumentException("The selected JVM does not support Java attachment or has disabled it. "
                    + "Lunar started with -XX:+DisableAttachMechanism must be restarted with attachment enabled before probing or runtime loading.");
            }
            throw failure;
        }
    }

    /** A load error is only a misreport when the agent actually ran and recorded a status. */
    static boolean acceptsMisreportedLoad(String status) { return status != null; }

    static void checkPreviousInitialization(String status) {
        if ("failed".equals(status)) {
            throw new IllegalArgumentException("Myah initialization already failed in this Minecraft process. Save and restart Minecraft before retrying. See [MYAH ATTACH] in the client log for the original error.");
        }
    }

    static Path validateMod(String argument) throws Exception {
        Path path = Paths.get(argument).toRealPath();
        if (!Files.isRegularFile(path)) {
            throw new IllegalArgumentException("The Myah jar must be a regular file");
        }
        try (JarFile jar = new JarFile(path.toFile())) {
            if ((jar.getJarEntry("dev/myah/core/RuntimeBootstrap.class") == null
                && jar.getJarEntry("dev/myah/core/LunarBootstrap.class") == null)
                || jar.getJarEntry("mcmod.info") == null) {
                throw new IllegalArgumentException("Use a Myah release jar built with runtime loading support");
            }
        }
        return path;
    }
}
