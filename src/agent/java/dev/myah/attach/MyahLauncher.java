package dev.myah.attach;

import java.io.File;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/** Unattended CLI for supported already-running clients. No game or launcher processes are started. */
public final class MyahLauncher {
    private MyahLauncher() { }

    public static void main(String[] arguments) {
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

    private static void run(Options options) throws Exception {
        if (options.help) {
            System.out.println("Myah Launcher - load Myah into an already-running Minecraft 1.8.9 client");
            System.out.println("  --client auto|forge|oneclient  Target loader (default: auto)");
            System.out.println("  --instance <id>        Select a Prism instance by folder ID");
            System.out.println("  --pid <id>             Select an exact compatible process");
            System.out.println("  --mod <myah.jar>       Release jar (default: the one beside this launcher)");
            System.out.println("  --wait <seconds>       Wait for a matching client to finish starting (default: 0)");
            System.out.println("  --list                 List compatible running clients without loading Myah");
            return;
        }
        Path mod = options.list ? null : AttachLauncher.validateMod(options.mod == null
            ? bundledMod().toString() : options.mod);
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
        throw new IllegalArgumentException("No matching Minecraft 1.8.9 process. Use --list, --instance or --wait.");
    }

    private static List<Target> discover() throws Exception {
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
                String client = detectClient(properties, hasForgeCompat(directory));
                if (client != null) targets.add(new Target(id, instanceId(directory), client));
            } catch (Exception unavailable) {
                // A process can exit or disallow attach while it is being discovered.
            } finally {
                if (vm != null) virtualMachine.getMethod("detach").invoke(vm);
            }
        }
        return targets;
    }

    static boolean gameEntryPoint(String name) {
        String value = name.toLowerCase(Locale.ROOT);
        return value.contains("prismlauncher.entrypoint") || value.contains("multimc.entrypoint")
            || value.contains("knotclient") || value.contains("net.minecraft.client.main.main")
            || value.contains("net.minecraft.launchwrapper.launch");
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
        return ("auto".equals(options.client) || options.client.equals(target.client))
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
        Target(String id, String instance) { this(id, instance, "oneclient"); }
        Target(String id, String instance, String client) { this.id = id; this.instance = instance; this.client = client; }
        String label() { return "forge".equals(client) ? "Forge 1.8.9" : "OneClient / Forge Compat"; }
    }

    static final class Options {
        String pid, instance, mod;
        String client = "auto";
        int waitSeconds;
        boolean help, list;

        static Options parse(String[] arguments) {
            Options options = new Options();
            java.util.Set<String> seen = new java.util.HashSet<String>();
            for (int index = 0; index < arguments.length; index++) {
                String key = arguments[index];
                if (!seen.add(key)) throw new IllegalArgumentException("Duplicate option: " + key);
                if ("--help".equals(key)) { options.help = true; continue; }
                if ("--list".equals(key)) { options.list = true; continue; }
                if (!java.util.Arrays.asList("--client", "--pid", "--instance", "--mod", "--wait").contains(key)) {
                    throw new IllegalArgumentException("Unknown option: " + key + ". Use --help.");
                }
                if (++index >= arguments.length || arguments[index].startsWith("--")) {
                    throw new IllegalArgumentException("Missing value for " + key);
                }
                String value = arguments[index];
                if ("--client".equals(key)) {
                    options.client = value.toLowerCase(Locale.ROOT);
                    if (!java.util.Arrays.asList("auto", "forge", "oneclient").contains(options.client)) {
                        throw new IllegalArgumentException("Supported client selectors: auto, forge, oneclient (Minecraft 1.8.9).");
                    }
                }
                if ("--pid".equals(key)) {
                    if (!value.matches("[1-9][0-9]*")) throw new IllegalArgumentException("--pid must be a positive process ID");
                    options.pid = value;
                }
                if ("--instance".equals(key)) options.instance = value;
                if ("--mod".equals(key)) options.mod = value;
                if ("--wait".equals(key)) {
                    try { options.waitSeconds = Integer.parseInt(value); }
                    catch (NumberFormatException invalid) { throw new IllegalArgumentException("--wait must be 0-600 seconds"); }
                    if (options.waitSeconds < 0 || options.waitSeconds > 600) {
                        throw new IllegalArgumentException("--wait must be 0-600 seconds");
                    }
                }
            }
            return options;
        }
    }
}
