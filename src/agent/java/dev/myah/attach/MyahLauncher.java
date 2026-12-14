package dev.myah.attach;

import java.io.File;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * Unattended CLI for supported already-running clients, plus Lunar Client install support.
 * No game or launcher processes are started.
 */
public final class MyahLauncher {
    static final String LUNAR_FORGE_FOLDER = "forge-1.8.9";

    private MyahLauncher() { }

    public static void main(String[] arguments) {
        if (arguments.length == 0) {
            javax.swing.SwingUtilities.invokeLater(LoaderWindow::open);
            return;
        }
        try {
            run(Options.parse(arguments));
        } catch (IllegalArgumentException failure) {
            System.err.println("Myah Launcher: " + failure.getMessage());
            System.exit(1);
        } catch (Exception failure) {
            // Attach errors may contain target details; never print VM arguments or properties.
            System.err.println("Myah Launcher: " + failure.getClass().getSimpleName()
                + ". Check the client's [MYAH ATTACH] diagnostics.");
            System.exit(1);
        }
    }

    static void run(Options options) throws Exception {
        if (options.help) {
            System.out.println("Myah Launcher - load Myah into an already-running Minecraft 1.8.9 client");
            System.out.println("  --client auto|forge|oneclient|lunar|badlion  Target loader (default: auto)");
            System.out.println("                         lunar installs Myah into Lunar Client's Forge 1.8.9 mods folder");
            System.out.println("                         badlion loads Myah into a running Badlion Client 1.8.9");
            System.out.println("  --instance <id>        Select a Prism instance by folder ID");
            System.out.println("  --pid <id>             Select an exact compatible process");
            System.out.println("  --mod <myah.jar>       Release jar (default: the one beside this launcher)");
            System.out.println("  --wait <seconds>       Wait for a matching client to finish starting (default: 0)");
            System.out.println("  --lunar-dir <path>     Lunar Client data folder (default: %USERPROFILE%\\.lunarclient)");
            System.out.println("  --list                 List compatible running clients without loading Myah");
            System.out.println("  --verify               Verify the complete signed launcher package without attaching");
            System.out.println("  --probe                With --client lunar|badlion: inspect runtime capabilities without initializing Myah");
            System.out.println("  --runtime              With --client lunar: native runtime loading using the bundled compatibility build");
            System.out.println("  --open-gui             With --client lunar|badlion: open Myah in an already-injected client");
            return;
        }
        Path launcherDirectory = new File(MyahLauncher.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toPath().getParent();
        if (!options.list) {
            String version = LauncherIntegrity.verifyDirectory(LauncherIntegrity.imageRoot(launcherDirectory));
            if (options.verify) {
                LunarSettingsBridge.checkRuntime();
                System.out.println("Verified ML-DSA-65 launcher package " + version);
                return;
            }
        }
        // Badlion disables the Java Attach API, so every Badlion action uses the native route.
        if ("badlion".equals(options.client)) {
            NativeLunarLauncher.run(options, launcherDirectory, NativeLunarLauncher.Client.BADLION);
            return;
        }
        if ("lunar".equals(options.client) && (options.runtime || options.openGui
            || options.probe && NativeLunarLauncher.available(launcherDirectory))) {
            NativeLunarLauncher.run(options, launcherDirectory, NativeLunarLauncher.Client.LUNAR);
            return;
        }
        if (options.probe) {
            if (options.pid != null) {
                // Attach-disabled JVMs are omitted from VirtualMachine.list(), even with an exact PID.
                System.out.println(AttachLauncher.probeLunar(options.pid));
                return;
            }
            List<Target> targets = new ArrayList<Target>();
            for (String id : runningLunarProcesses()) targets.add(new Target(id, "lunar", "lunar"));
            Target target = select(targets, options);
            if (target == null) throw new IllegalArgumentException("No matching Lunar process. Start Lunar 1.8.9 and leave it at the main menu.");
            System.out.println(AttachLauncher.probeLunar(target.id));
            return;
        }
        if ("lunar".equals(options.client) && !options.list && !options.runtime) {
            installLunar(options);
            return;
        }
        Path mod = options.list ? null : AttachLauncher.validateMod(options.mod == null
            ? bundledMod().toString() : options.mod);
        if (mod != null) LauncherIntegrity.verifyMod(mod);
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(options.waitSeconds);
        boolean waitingShown = false;
        Target waitingTarget = null;
        do {
            List<Target> targets = discover();
            if (options.list) {
                int count = 0;
                for (Target target : targets) if (matches(target, options)) {
                    System.out.println(target.id + "  " + target.label() + "  " + target.instance);
                    count++;
                }
                if (count == 0) System.out.println("No compatible matching Minecraft 1.8.9 processes found.");
                return;
            }
            Target target = select(targets, options);
            waitingTarget = target;
            if (target != null && AttachLauncher.loadInto(target.id, mod)) {
                System.out.println("Myah loaded into " + target.label() + " (PID " + target.id + ", instance " + target.instance + ").");
                System.out.println("Open Myah with your configured key (default I) or /myah gui.");
                return;
            }
            if (System.nanoTime() >= deadline) break;
            if (!waitingShown) {
                System.out.println("Waiting for the selected client to become ready...");
                waitingShown = true;
            }
            Thread.sleep(1000L);
        } while (true);
        if (waitingTarget != null) {
            throw new IllegalArgumentException("Found " + waitingTarget.label() + " PID " + waitingTarget.id
                + ", but Minecraft is still initializing. Retry with --wait 60.");
        }
        if (!runningLunarProcesses().isEmpty()) {
            throw new IllegalArgumentException("Lunar Client is running. Use --client lunar --runtime for experimental Forge runtime loading, "
                + "or --client lunar to install for the next start.");
        }
        try {
            if (!NativeLunarLauncher.discoverWindowsProcesses(NativeLunarLauncher.Client.BADLION).isEmpty()) {
                throw new IllegalArgumentException("Badlion Client is running. Use --client badlion to load Myah into it.");
            }
        } catch (IllegalArgumentException hint) {
            throw hint;
        } catch (Exception unavailable) {
            // Discovery is only used for this hint.
        }
        throw new IllegalArgumentException("No matching Minecraft 1.8.9 process. Use --list, --instance or --wait.");
    }

    /** Lunar's own Forge loader only picks up mods at startup, so Myah is installed for the next launch. */
    private static void installLunar(Options options) throws Exception {
        Path mod = AttachLauncher.validateMod(options.mod == null ? bundledMod().toString() : options.mod);
        LauncherIntegrity.verifyMod(mod);
        Path root = options.lunarDir != null ? Paths.get(options.lunarDir)
            : Paths.get(System.getProperty("user.home"), ".lunarclient");
        List<Path> installed = installIntoLunar(root, mod);
        for (Path target : installed) System.out.println("Installed Myah into " + target);
        if (runningLunarProcesses().isEmpty()) {
            System.out.println("Start Lunar Client 1.8.9 with the Forge loader to use Myah.");
        } else {
            System.out.println("Lunar Client is running: restart it (1.8.9, Forge loader) to load this Myah build.");
        }
    }

    /**
     * Copies the Myah jar into every Lunar profile that has a Forge 1.8.9 mods folder (or the default
     * 1.8 profile when none exist yet) and removes older Myah builds there. Other mods are never touched.
     */
    static List<Path> installIntoLunar(Path lunarRoot, Path mod) throws IOException {
        Path profiles = lunarRoot.resolve("profiles");
        if (!Files.isDirectory(profiles)) {
            throw new IllegalArgumentException("Lunar Client was not found at " + lunarRoot + ". Launch Lunar 1.8.9 once, or pass --lunar-dir.");
        }
        List<Path> folders = new ArrayList<Path>();
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(profiles)) {
            for (Path profile : entries) {
                Path folder = profile.resolve("mods").resolve(LUNAR_FORGE_FOLDER);
                if (Files.isDirectory(folder)) folders.add(folder);
            }
        }
        if (folders.isEmpty()) {
            Path defaultProfile = profiles.resolve("1.8");
            if (!Files.isDirectory(defaultProfile)) {
                throw new IllegalArgumentException("No Lunar 1.8.9 profile found. Launch Lunar 1.8.9 with the Forge loader once, then retry.");
            }
            folders.add(Files.createDirectories(defaultProfile.resolve("mods").resolve(LUNAR_FORGE_FOLDER)));
        }
        java.util.Collections.sort(folders);
        String name = mod.getFileName().toString();
        List<Path> installed = new ArrayList<Path>();
        for (Path folder : folders) {
            Path target = folder.resolve(name);
            if (!(Files.isRegularFile(target) && sameContent(mod, target))) {
                Path temporary = Files.createTempFile(folder, "myah-", ".tmp");
                try {
                    Files.copy(mod, temporary, StandardCopyOption.REPLACE_EXISTING);
                    Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(temporary);
                }
            }
            try (DirectoryStream<Path> old = Files.newDirectoryStream(folder, "myah-1.8.9-*.jar")) {
                for (Path jar : old) {
                    if (jar.getFileName().toString().equals(name)) continue;
                    try {
                        Files.delete(jar);
                    } catch (IOException locked) {
                        throw new IllegalArgumentException("Could not remove the old " + jar.getFileName()
                            + ". Close Lunar Client, then run this again.");
                    }
                }
            }
            installed.add(target);
        }
        return installed;
    }

    private static boolean sameContent(Path first, Path second) throws IOException {
        return Files.size(first) == Files.size(second)
            && java.util.Arrays.equals(Files.readAllBytes(first), Files.readAllBytes(second));
    }

    /** Lunar is identified by its JVM main class; probing is an explicit separate action. */
    private static List<String> runningLunarProcesses() {
        List<String> ids = new ArrayList<String>();
        try {
            Class<?> virtualMachine = Class.forName("com.sun.tools.attach.VirtualMachine");
            Class<?> descriptorType = Class.forName("com.sun.tools.attach.VirtualMachineDescriptor");
            for (Object descriptor : (List<?>) virtualMachine.getMethod("list").invoke(null)) {
                if (lunarEntryPoint((String) descriptorType.getMethod("displayName").invoke(descriptor))) {
                    ids.add((String) descriptorType.getMethod("id").invoke(descriptor));
                }
            }
        } catch (Exception unavailable) {
            // Detection is only used for hints.
        }
        try {
            for (String id : NativeLunarLauncher.discoverWindowsProcesses(NativeLunarLauncher.Client.LUNAR)) if (!ids.contains(id)) ids.add(id);
        } catch (Exception unavailable) {
            // Discovery may be unavailable on restricted Windows installations; --pid remains exact.
        }
        return ids;
    }

    static boolean lunarEntryPoint(String name) {
        return name != null && name.toLowerCase(Locale.ROOT).contains("com.moonsworth.lunar");
    }

    static List<Target> discover() throws Exception {
        Class<?> virtualMachine = Class.forName("com.sun.tools.attach.VirtualMachine");
        Class<?> descriptorType = Class.forName("com.sun.tools.attach.VirtualMachineDescriptor");
        List<?> descriptors = (List<?>) virtualMachine.getMethod("list").invoke(null);
        List<Target> targets = new ArrayList<Target>();
        for (Object descriptor : descriptors) {
            String displayName = (String) descriptorType.getMethod("displayName").invoke(descriptor);
            if (!gameEntryPoint(displayName)) continue;
            String id = (String) descriptorType.getMethod("id").invoke(descriptor);
            Object vm = null;
            try {
                vm = virtualMachine.getMethod("attach", String.class).invoke(null, id);
                Properties properties = (Properties) virtualMachine.getMethod("getSystemProperties").invoke(vm);
                Path directory = Paths.get(properties.getProperty("user.dir", ""));
                String client = lunarEntryPoint(displayName) ? "lunar" : detectClient(properties, hasForgeCompat(directory));
                if (client != null) targets.add(new Target(id, instanceId(directory), client,
                    "lunar".equals(client) ? gameVersion(properties.getProperty("sun.java.command", "")) : "1.8.9"));
            } catch (Exception unavailable) {
                // A process can exit or disallow attach while it is being discovered.
            } finally {
                if (vm != null) virtualMachine.getMethod("detach").invoke(vm);
            }
        }
        for (NativeLunarLauncher.Client client : NativeLunarLauncher.Client.values()) {
            String name = client.name().toLowerCase(Locale.ROOT);
            try {
                for (java.util.Map.Entry<String, String> process : NativeLunarLauncher.discoverWindowsVersions(client).entrySet()) {
                    String id = process.getKey();
                    boolean known = false;
                    for (Target target : targets) if (id.equals(target.id)) { known = true; break; }
                    if (!known) targets.add(new Target(id, name, name, process.getValue()));
                }
            } catch (Exception unavailable) {
                // Java Attach discovery remains available when Windows process queries are restricted.
            }
        }
        return targets;
    }

    static boolean gameEntryPoint(String name) {
        String value = name.toLowerCase(Locale.ROOT);
        return value.contains("prismlauncher.entrypoint") || value.contains("multimc.entrypoint")
            || value.contains("knotclient") || value.contains("net.minecraft.client.main.main")
            || value.contains("net.minecraft.launchwrapper.launch") || lunarEntryPoint(name);
    }

    static String gameVersion(String command) {
        java.util.regex.Matcher version = java.util.regex.Pattern.compile("--version\\s+\"?([0-9]+\\.[0-9]+(?:\\.[0-9]+)?)\\b").matcher(command);
        return version.find() ? version.group(1) : "unknown";
    }

    static String detectClient(Properties properties, boolean forgeCompat) {
        String fabricVersion = properties.getProperty("fabric.gameVersion");
        if (fabricVersion != null) return "1.8.9".equals(fabricVersion) && forgeCompat ? "oneclient" : null;
        for (String entry : properties.getProperty("java.class.path", "").split(java.util.regex.Pattern.quote(File.pathSeparator))) {
            String normalized = entry.replace('\\', '/').toLowerCase(Locale.ROOT);
            String name = normalized.substring(normalized.lastIndexOf('/') + 1);
            if (name.matches("forge(?:src)?-1\\.8\\.9-.*\\.jar")) return "forge";
        }
        return null;
    }

    private static boolean hasForgeCompat(Path directory) throws Exception {
        Path mods = directory.resolve("mods");
        if (!Files.isDirectory(mods)) return false;
        try (DirectoryStream<Path> jars = Files.newDirectoryStream(mods, "forgecompat-*.jar")) {
            for (Path jar : jars) if (Files.isRegularFile(jar)) return true;
        }
        return false;
    }

    static String instanceId(Path directory) {
        Path normalized = directory.toAbsolutePath().normalize();
        String folder = normalized.getFileName().toString();
        if ((".minecraft".equalsIgnoreCase(folder) || "minecraft".equalsIgnoreCase(folder)) && normalized.getParent() != null) {
            normalized = normalized.getParent();
        }
        return normalized.getFileName().toString();
    }

    static Target select(List<Target> targets, Options options) {
        Target selected = null;
        for (Target target : targets) {
            if (!matches(target, options)) continue;
            if (selected != null) {
                throw new IllegalArgumentException("Multiple clients match. Choose one with --instance or --pid; use --list for IDs.");
            }
            selected = target;
        }
        return selected;
    }

    private static boolean matches(Target target, Options options) {
        boolean nativeOnly = "lunar".equals(target.client) || "badlion".equals(target.client);
        return ("auto".equals(options.client) && (!nativeOnly || options.list) || options.client.equals(target.client))
            && (options.pid == null || options.pid.equals(target.id))
            && (options.instance == null || options.instance.equalsIgnoreCase(target.instance));
    }

    private static Path bundledMod() throws Exception {
        File self = new File(MyahLauncher.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path directory = self.toPath().getParent();
        Path selected = null;
        try (DirectoryStream<Path> jars = Files.newDirectoryStream(directory, "myah-1.8.9-*.jar")) {
            for (Path jar : jars) {
                if (jar.getFileName().toString().endsWith("-sources.jar")) continue;
                if (selected != null) throw new IllegalArgumentException("Multiple Myah jars beside the launcher. Specify --mod.");
                selected = jar;
            }
        }
        if (selected == null) throw new IllegalArgumentException("No Myah release beside the launcher. Specify --mod <myah.jar>.");
        return selected;
    }

    static final class Target {
        final String id;
        final String instance;
        final String client;
        final String version;
        Target(String id, String instance) { this(id, instance, "oneclient"); }
        Target(String id, String instance, String client) { this(id, instance, client, "lunar".equals(client) ? "unknown" : "1.8.9"); }
        Target(String id, String instance, String client, String version) {
            this.id = id; this.instance = instance; this.client = client; this.version = version;
        }
        String label() {
            return "lunar".equals(client) ? "Lunar Client" : "badlion".equals(client) ? "Badlion Client"
                : "forge".equals(client) ? "Forge 1.8.9" : "OneClient / Forge Compat";
        }
    }

    static final class Options {
        String pid, instance, mod, lunarDir;
        String client = "auto";
        int waitSeconds;
        boolean help, list, probe, runtime, openGui, verify;

        static Options parse(String[] arguments) {
            Options options = new Options();
            java.util.Set<String> seen = new java.util.HashSet<String>();
            for (int index = 0; index < arguments.length; index++) {
                String key = arguments[index];
                if (!seen.add(key)) throw new IllegalArgumentException("Duplicate option: " + key);
                if ("--help".equals(key)) { options.help = true; continue; }
                if ("--list".equals(key)) { options.list = true; continue; }
                if ("--verify".equals(key)) { options.verify = true; continue; }
                if ("--probe".equals(key)) { options.probe = true; continue; }
                if ("--runtime".equals(key)) { options.runtime = true; continue; }
                if ("--open-gui".equals(key)) { options.openGui = true; continue; }
                if (!java.util.Arrays.asList("--client", "--pid", "--instance", "--mod", "--wait", "--lunar-dir").contains(key)) {
                    throw new IllegalArgumentException("Unknown option: " + key + ". Use --help.");
                }
                if (++index >= arguments.length || arguments[index].startsWith("--")) {
                    throw new IllegalArgumentException("Missing value for " + key);
                }
                String value = arguments[index];
                if ("--client".equals(key)) {
                    options.client = value.toLowerCase(Locale.ROOT);
                    if (!java.util.Arrays.asList("auto", "forge", "oneclient", "lunar", "badlion").contains(options.client)) {
                        throw new IllegalArgumentException("Supported client selectors: auto, forge, oneclient, lunar, badlion (Minecraft 1.8.9).");
                    }
                }
                if ("--pid".equals(key)) {
                    if (!value.matches("[1-9][0-9]*")) throw new IllegalArgumentException("--pid must be a positive process ID");
                    options.pid = value;
                }
                if ("--instance".equals(key)) options.instance = value;
                if ("--mod".equals(key)) options.mod = value;
                if ("--lunar-dir".equals(key)) options.lunarDir = value;
                if ("--wait".equals(key)) {
                    try { options.waitSeconds = Integer.parseInt(value); }
                    catch (NumberFormatException invalid) { throw new IllegalArgumentException("--wait must be 0-600 seconds"); }
                    if (options.waitSeconds < 0 || options.waitSeconds > 600) {
                        throw new IllegalArgumentException("--wait must be 0-600 seconds");
                    }
                }
            }
            if (options.verify && arguments.length != 1) throw new IllegalArgumentException("Use --verify on its own");
            boolean nativeClient = "lunar".equals(options.client) || "badlion".equals(options.client);
            if (options.probe && (!nativeClient || options.runtime || options.openGui || options.list || options.mod != null
                || options.lunarDir != null || options.instance != null || seen.contains("--wait"))) {
                throw new IllegalArgumentException("Use --probe with --client lunar or badlion and optional --pid only.");
            }
            if ((options.runtime || options.openGui) && (!nativeClient || options.list || options.lunarDir != null || options.instance != null)) {
                throw new IllegalArgumentException("Use native actions with --client lunar or badlion; select a process with --pid rather than --instance.");
            }
            if ("badlion".equals(options.client) && (options.list || options.lunarDir != null || options.instance != null)) {
                throw new IllegalArgumentException("Use --client badlion with optional --pid, --wait, --mod, --probe or --open-gui.");
            }
            if (options.openGui && !options.runtime && options.mod != null) {
                throw new IllegalArgumentException("--mod requires --runtime when opening the Lunar GUI.");
            }
            return options;
        }
    }
}
