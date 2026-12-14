package dev.myah.attach;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Packaged native route for Lunar and Badlion JVMs, which disable the Java Attach API. */
final class NativeLunarLauncher {
    private NativeLunarLauncher() { }

    /** Clients that run Myah in an isolated loader through the native agent. */
    enum Client {
        LUNAR("Lunar", "Lunar 1.8.9", "myah-lunar-1.8.9-*.jar", "plain Lunar compatibility build",
            "(?i)(?:^|\\s)com\\.moonsworth\\.lunar\\.[A-Za-z0-9_.$]+"),
        // Badlion's launcher puts its versioned game jar on the classpath; only 1.8.9 is supported.
        BADLION("Badlion", "Badlion Client 1.8.9", "myah-badlion-1.8.9-*.jar", "Badlion compatibility build",
            "(?i)[\\\\/]BLClient[\\\\/][^\\\\/;]+[\\\\/]1\\.8\\.9[\\\\/]BLClient\\.jar");

        final String label, product, jarGlob, jarDescription, commandLinePattern;

        Client(String label, String product, String jarGlob, String jarDescription, String commandLinePattern) {
            this.label = label; this.product = product; this.jarGlob = jarGlob;
            this.jarDescription = jarDescription; this.commandLinePattern = commandLinePattern;
        }
    }

    static boolean available(Path directory) {
        return Files.isRegularFile(directory.resolve("myah-native-loader.exe"))
            && Files.isRegularFile(directory.resolve("myah-native-agent.dll"));
    }

    static void run(MyahLauncher.Options options, Path directory, Client client) throws Exception {
        if (!available(directory)) {
            throw new IllegalArgumentException("The packaged native loader is missing. Use a complete Myah Launcher package with its adjacent native files.");
        }
        Path agent = bundled(directory, "myah-runtime-agent*.jar", "runtime agent");
        String pid = options.pid;
        if (pid == null) {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(options.waitSeconds);
            do {
                pid = selectProcessId(discoverWindowsProcesses(client), client);
                if (pid != null || System.nanoTime() >= deadline) break;
                Thread.sleep(500L);
            } while (true);
        }
        if (pid == null) throw new IllegalArgumentException("No running " + client.label + " JVM found. Start "
            + client.product + " or select its Java PID with --pid.");
        Path executable = directory.resolve("myah-native-loader.exe");
        if (options.probe) {
            invoke(executable, pid, agent, "--probe", null);
            return;
        }
        if (options.openGui && !options.runtime) {
            invoke(executable, pid, agent, "--open-gui", null);
            return;
        }
        Path mod = AttachLauncher.validateMod(options.mod == null
            ? bundled(directory, client.jarGlob, client.jarDescription).toString() : options.mod);
        LauncherIntegrity.verifyMod(mod);
        invoke(executable, pid, agent, "--mod", mod);
        if (RuntimeAgent.isLunarJar(mod)) {
            String first = invoke(executable, pid, agent, "--probe", null);
            requireHealthy(first);
            long firstTicks = ticks(first);
            if (firstTicks < 0) throw new IllegalArgumentException("Myah's " + client.label + " probe returned no usable client tick counter.");
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5L);
            boolean ticking = false;
            do {
                Thread.sleep(500L);
                String next = invoke(executable, pid, agent, "--probe", null);
                requireHealthy(next);
                if (ticks(next) > firstTicks) { ticking = true; break; }
            } while (System.nanoTime() < deadline);
            if (!ticking) throw new IllegalArgumentException("Myah initialized but its client ticks did not advance. Keep "
                + client.label + " responsive and check the bridge diagnostics.");
            invoke(executable, pid, agent, "--open-gui", null);
            System.out.println("Myah is active in " + client.label + " with ready hooks and advancing client ticks (PID " + pid + ").");
        } else {
            System.out.println("Myah Forge runtime startup accepted in " + client.label + " (PID " + pid + ").");
        }
    }

    static Path bundled(Path directory, String glob, String description) throws Exception {
        Path selected = null;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, glob)) {
            for (Path file : files) {
                if (!Files.isRegularFile(file) || file.getFileName().toString().endsWith("-sources.jar")) continue;
                if (selected != null) throw new IllegalArgumentException("Multiple " + description + " files are bundled. Use one complete launcher release.");
                selected = file;
            }
        }
        if (selected == null) throw new IllegalArgumentException("The launcher package is missing its " + description + ".");
        return selected;
    }

    private static String invoke(Path executable, String pid, Path agent, String action, Path mod) throws Exception {
        List<String> arguments = command(executable, pid, agent, action, mod);
        final Process child = new ProcessBuilder(arguments).redirectInput(ProcessBuilder.Redirect.INHERIT)
            .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        final StringBuffer output = new StringBuffer();
        Thread reader = new Thread(new Runnable() {
            @Override public void run() {
                try (BufferedReader lines = new BufferedReader(new InputStreamReader(child.getInputStream(), StandardCharsets.UTF_8))) {
                    for (String line; (line = lines.readLine()) != null;) {
                        System.out.println(line);
                        if (output.length() + line.length() < 32768) output.append(line).append('\n');
                    }
                } catch (java.io.IOException unavailable) {
                    // Missing completion fields below fail verification if the output stream is lost.
                }
            }
        }, "myah-native-output");
        reader.setDaemon(true);
        reader.start();
        if (!child.waitFor(100, TimeUnit.SECONDS)) {
            child.destroyForcibly();
            throw new IllegalArgumentException("The native loader timed out. Its JVM worker may still be running; wait for it to finish before retrying.");
        }
        if (child.exitValue() != 0) {
            throw new IllegalArgumentException("The native request failed. Check the native loader output and the client's [MYAH ATTACH] diagnostics.");
        }
        reader.join(1000L);
        return output.toString();
    }

    static void requireHealthy(String report) {
        if (!"true".equals(field(report, "myah.lunar.active")) || !"ready".equals(field(report, "myah.lunar.events"))) {
            throw new IllegalArgumentException("Myah's compatibility bridge is not healthy. The probe must report active=true and events=ready.");
        }
    }

    static long ticks(String report) {
        try { return Long.parseLong(field(report, "myah.lunar.ticks")); }
        catch (NumberFormatException unavailable) { return -1L; }
    }

    private static String field(String report, String key) {
        String prefix = key + ": ";
        for (String line : report.split("\\r?\\n")) if (line.startsWith(prefix)) return line.substring(prefix.length()).trim();
        return "";
    }

    static List<String> command(Path executable, String pid, Path agent, String action, Path mod) {
        List<String> arguments = new ArrayList<String>();
        arguments.add(executable.toAbsolutePath().toString());
        arguments.add(pid);
        arguments.add(agent.toAbsolutePath().toString());
        arguments.add(action);
        if (mod != null) arguments.add(mod.toAbsolutePath().toString());
        return arguments;
    }

    static String selectProcessId(List<String> ids, Client client) {
        if (ids.size() > 1) throw new IllegalArgumentException("Multiple " + client.label + " JVMs are running. Select one with --pid.");
        return ids.isEmpty() ? null : ids.get(0);
    }

    static List<String> parseProcessIds(String output) {
        LinkedHashSet<String> ids = new LinkedHashSet<String>();
        for (String line : output.split("\\r?\\n")) {
            String value = line.trim();
            if (value.matches("[1-9][0-9]{0,9}")) ids.add(value);
        }
        return new ArrayList<String>(ids);
    }

    static List<String> discoverWindowsProcesses(Client client) throws Exception {
        return new ArrayList<String>(discoverWindowsVersions(client).keySet());
    }

    static java.util.Map<String, String> discoverWindowsVersions(Client client) throws Exception {
        java.util.Map<String, String> versions = new java.util.LinkedHashMap<String, String>();
        if (!System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("windows")) {
            return versions;
        }
        String root = System.getenv("SystemRoot");
        if (root == null) return versions;
        Path powershell = Paths.get(root, "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
        // Only PIDs and numeric Minecraft versions leave PowerShell; never expose launch arguments.
        String script = "Get-CimInstance Win32_Process | "
            + "Where-Object { ($_.Name -eq 'java.exe' -or $_.Name -eq 'javaw.exe') -and "
            + "$_.CommandLine -match '" + client.commandLinePattern.replace("'", "''") + "' } | "
            + "ForEach-Object { $v = '" + (client == Client.BADLION ? "1.8.9" : "unknown") + "'; "
            + "if ($_.CommandLine -match '--version\\s+[\\x22]?([0-9]+\\.[0-9]+(?:\\.[0-9]+)?)\\b') { $v = $matches[1] }; "
            + "[string]$_.ProcessId + '|' + $v }";
        Process query = new ProcessBuilder(powershell.toString(), "-NoProfile", "-NonInteractive", "-Command", script)
            .redirectErrorStream(true).start();
        if (!query.waitFor(10, TimeUnit.SECONDS)) {
            query.destroyForcibly();
            return versions;
        }
        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(query.getInputStream(), StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                if (output.length() + line.length() > 16384) break;
                output.append(line).append('\n');
            }
        }
        if (query.exitValue() == 0) {
            for (String line : output.toString().split("\\r?\\n")) {
                String[] fields = line.trim().split("\\|", -1);
                if (fields.length == 2 && fields[0].matches("[1-9][0-9]*")
                    && fields[1].matches("unknown|[0-9]+\\.[0-9]+(?:\\.[0-9]+)?")) versions.put(fields[0], fields[1]);
            }
        }
        return versions;
    }
}
