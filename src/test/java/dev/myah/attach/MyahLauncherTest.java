package dev.myah.attach;

import java.nio.file.Paths;
import java.util.Arrays;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public final class MyahLauncherTest {
    @Test public void extractsOnlyMinecraftVersionFromLaunchArguments() {
        assertEquals("1.8.9", MyahLauncher.gameVersion("Main --version 1.8.9 --other value"));
        assertEquals("1.21.11", MyahLauncher.gameVersion("Main --version \"1.21.11\""));
        assertEquals("unknown", MyahLauncher.gameVersion("Main --notversion 1.8.9"));
    }
    @Test public void selectsTheRequestedInstanceWithoutGuessing() {
        MyahLauncher.Target first = new MyahLauncher.Target("100", "oneclient-a");
        MyahLauncher.Target second = new MyahLauncher.Target("200", "oneclient-b");
        assertSame(second, MyahLauncher.select(Arrays.asList(first, second),
            MyahLauncher.Options.parse(new String[] {"--client", "oneclient", "--instance", "oneclient-b"})));
        assertSame(first, MyahLauncher.select(Arrays.asList(first, second),
            MyahLauncher.Options.parse(new String[] {"--pid", "100"})));
    }

    @Test(expected = IllegalArgumentException.class) public void rejectsAmbiguousTargets() {
        MyahLauncher.select(Arrays.asList(new MyahLauncher.Target("100", "a"), new MyahLauncher.Target("200", "b")),
            MyahLauncher.Options.parse(new String[0]));
    }

    @Test public void neverFallsBackToAnotherProcessWhenTheSelectorDoesNotMatch() {
        assertNull(MyahLauncher.select(Arrays.asList(new MyahLauncher.Target("100", "oneclient")),
            MyahLauncher.Options.parse(new String[] {"--pid", "200"})));
    }

    @Test public void rejectsInvalidOptionsAndUnsupportedClients() {
        for (String[] arguments : new String[][] {{"--wait", "-1"}, {"--wait", "601"}, {"--wait", "x"},
            {"--pid", "0"}, {"--instance"}, {"--client", "feather"}, {"--launch", "oneclient"},
            {"--pid", "100", "--pid", "200"}}) {
            try { MyahLauncher.Options.parse(arguments); fail(Arrays.toString(arguments)); }
            catch (IllegalArgumentException expected) { }
        }
    }

    @Test public void recognizesGameEntryPointsWithoutSelectingOtherJavaApplications() {
        assertTrue(MyahLauncher.gameEntryPoint("org.prismlauncher.EntryPoint"));
        assertTrue(MyahLauncher.gameEntryPoint("net.fabricmc.loader.impl.launch.knot.KnotClient"));
        assertTrue(MyahLauncher.gameEntryPoint("com.moonsworth.lunar.genesis.Genesis"));
        assertFalse(MyahLauncher.gameEntryPoint("org.gradle.launcher.daemon.bootstrap.GradleDaemon"));
        assertEquals("oneclient-test", MyahLauncher.instanceId(Paths.get("instances", "oneclient-test", ".minecraft")));
        assertEquals("forge-test", MyahLauncher.instanceId(Paths.get("instances", "forge-test", "minecraft")));
    }

    @Test public void separatesNativeForgeAndOneClientSelectors() {
        MyahLauncher.Target forge = new MyahLauncher.Target("100", "1.8.9", "forge");
        MyahLauncher.Target one = new MyahLauncher.Target("200", "oneclient", "oneclient");
        assertSame(forge, MyahLauncher.select(Arrays.asList(forge, one),
            MyahLauncher.Options.parse(new String[] {"--client", "forge"})));
        assertSame(one, MyahLauncher.select(Arrays.asList(forge, one),
            MyahLauncher.Options.parse(new String[] {"--client", "oneclient"})));
        assertNull(MyahLauncher.select(Arrays.asList(forge),
            MyahLauncher.Options.parse(new String[] {"--client", "oneclient", "--pid", "100"})));
    }

    @Test public void detectsForge189WithoutDependingOnInstanceNames() {
        java.util.Properties properties = new java.util.Properties();
        properties.setProperty("java.class.path", "C:/libraries/launchwrapper-1.12.jar" + java.io.File.pathSeparator
            + "C:/libraries/net/minecraftforge/forge/1.8.9-11.15.1.2318-1.8.9/forge-1.8.9-11.15.1.2318-1.8.9-universal.jar");
        assertEquals("forge", MyahLauncher.detectClient(properties, false));
        properties.setProperty("java.class.path", "C:/libraries/forge-1.12.2-14.23.5.2859.jar");
        assertNull(MyahLauncher.detectClient(properties, false));
        properties.setProperty("java.class.path", "C:/libraries/minecraft-1.8.9.jar");
        assertNull(MyahLauncher.detectClient(properties, false));
    }

    @Test public void requiresTheExpectedFabricVersionAndCompatibilityLayerForOneClient() {
        java.util.Properties properties = new java.util.Properties();
        properties.setProperty("fabric.gameVersion", "1.8.9");
        assertEquals("oneclient", MyahLauncher.detectClient(properties, true));
        assertNull(MyahLauncher.detectClient(properties, false));
        properties.setProperty("fabric.gameVersion", "1.21.11");
        assertNull(MyahLauncher.detectClient(properties, true));
    }

    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void acceptsLunarAsAnInstallTarget() {
        MyahLauncher.Options options = MyahLauncher.Options.parse(new String[] {"--client", "LUNAR", "--lunar-dir", "x"});
        assertEquals("lunar", options.client);
        assertEquals("x", options.lunarDir);
        assertTrue(MyahLauncher.lunarEntryPoint("com.moonsworth.lunar.genesis.Genesis --version 1.8.9"));
        assertFalse(MyahLauncher.lunarEntryPoint("net.minecraft.launchwrapper.Launch"));
    }

    @Test public void probesOnlyTheExplicitLunarProcessWithoutRequiringAModJar() {
        MyahLauncher.Options options = MyahLauncher.Options.parse(new String[] {"--client", "lunar", "--probe", "--pid", "200"});
        assertTrue(options.probe);
        assertNull(options.mod);
        MyahLauncher.Target lunar = new MyahLauncher.Target("200", "lunar", "lunar");
        assertSame(lunar, MyahLauncher.select(Arrays.asList(new MyahLauncher.Target("100", "other", "forge"), lunar), options));
        assertNull(MyahLauncher.select(Arrays.asList(new MyahLauncher.Target("100", "lunar", "lunar")), options));
        assertEquals("Lunar Client", lunar.label());
    }

    @Test public void rejectsProbeOptionsThatWouldInstallOrLoadAModInstead() {
        for (String[] arguments : new String[][] {
            {"--probe"}, {"--client", "forge", "--probe"}, {"--client", "lunar", "--probe", "--list"},
            {"--client", "lunar", "--probe", "--mod", "myah.jar"},
            {"--client", "lunar", "--probe", "--lunar-dir", "x"},
            {"--client", "lunar", "--probe", "--instance", "x"},
            {"--client", "lunar", "--probe", "--wait", "0"},
            {"--client", "lunar", "--probe", "--runtime"}
        }) {
            try { MyahLauncher.Options.parse(arguments); fail(Arrays.toString(arguments)); }
            catch (IllegalArgumentException expected) { }
        }
    }

    @Test public void requiresAnExplicitLunarRuntimeSelectionWhileAllowingDiscoveryInLists() {
        MyahLauncher.Target lunar = new MyahLauncher.Target("200", "lunar", "lunar");
        List<MyahLauncher.Target> targets = Arrays.asList(lunar);
        assertNull(MyahLauncher.select(targets, MyahLauncher.Options.parse(new String[0])));
        assertNull(MyahLauncher.select(targets, MyahLauncher.Options.parse(new String[] {"--pid", "200"})));
        assertSame(lunar, MyahLauncher.select(targets, MyahLauncher.Options.parse(new String[] {"--list"})));
        MyahLauncher.Options options = MyahLauncher.Options.parse(new String[] {"--client", "lunar", "--runtime", "--pid", "200", "--wait", "60"});
        assertTrue(options.runtime);
        assertSame(lunar, MyahLauncher.select(targets, options));
        assertFalse(MyahLauncher.Options.parse(new String[] {"--client", "lunar"}).runtime);
    }

    @Test public void rejectsRuntimeOptionsForOtherClientsOrInstallActions() {
        for (String[] arguments : new String[][] {
            {"--runtime"}, {"--client", "forge", "--runtime"},
            {"--client", "lunar", "--runtime", "--list"},
            {"--client", "lunar", "--runtime", "--lunar-dir", "x"},
            {"--client", "lunar", "--runtime", "--instance", "x"},
            {"--open-gui"}, {"--client", "lunar", "--open-gui", "--probe"},
            {"--client", "lunar", "--open-gui", "--mod", "x"}
        }) {
            try { MyahLauncher.Options.parse(arguments); fail(Arrays.toString(arguments)); }
            catch (IllegalArgumentException expected) { }
        }
    }

    @Test public void acceptsThePackagedLunarGuiActionWithAnExactPid() {
        MyahLauncher.Options options = MyahLauncher.Options.parse(new String[] {"--client", "lunar", "--open-gui", "--pid", "200"});
        assertTrue(options.openGui);
        assertFalse(options.runtime);
        assertEquals("200", options.pid);
    }

    @Test public void discoversOnlyPidsWithoutExposingProcessCommandLines() {
        assertEquals(Arrays.asList("123", "456"), NativeLunarLauncher.parseProcessIds("123\r\n0\r\n456\r\n123\r\nnot-a-pid\r\n-12\r\n"));
        NativeLunarLauncher.Client lunar = NativeLunarLauncher.Client.LUNAR;
        assertEquals("123", NativeLunarLauncher.selectProcessId(Arrays.asList("123"), lunar));
        assertNull(NativeLunarLauncher.selectProcessId(java.util.Collections.<String>emptyList(), lunar));
        try { NativeLunarLauncher.selectProcessId(Arrays.asList("123", "456"), lunar); fail("Ambiguous Lunar processes must require --pid"); }
        catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("--pid")); }
    }

    @Test public void acceptsBadlionInjectionProbeAndGuiActions() {
        MyahLauncher.Options inject = MyahLauncher.Options.parse(new String[] {"--client", "badlion", "--wait", "30"});
        assertEquals("badlion", inject.client);
        assertEquals(30, inject.waitSeconds);
        assertTrue(MyahLauncher.Options.parse(new String[] {"--client", "badlion", "--probe", "--pid", "200"}).probe);
        assertTrue(MyahLauncher.Options.parse(new String[] {"--client", "badlion", "--open-gui"}).openGui);
        for (String[] arguments : new String[][] {{"--client", "badlion", "--list"}, {"--client", "badlion", "--instance", "x"},
            {"--client", "badlion", "--lunar-dir", "x"}}) {
            try { MyahLauncher.Options.parse(arguments); fail(Arrays.toString(arguments)); }
            catch (IllegalArgumentException expected) { }
        }
    }

    @Test public void matchesOnlyBadlion189CommandLinesForBadlionDiscovery() {
        java.util.regex.Pattern badlion = java.util.regex.Pattern.compile(NativeLunarLauncher.Client.BADLION.commandLinePattern);
        java.util.regex.Pattern lunar = java.util.regex.Pattern.compile(NativeLunarLauncher.Client.LUNAR.commandLinePattern);
        String badlion189 = "javaw.exe -cp \"C:\\Users\\x\\AppData\\Roaming\\.minecraft\\versions\\BLClient\\PRODUCTION4\\1.8.9\\BLClient.jar;"
            + "C:\\lib\\gson.jar\" net.minecraft.client.main.Main --version 1.8.9";
        String badlionModern = "javaw.exe -cp \"C:\\x\\versions\\BLClient\\PRODUCTION4\\1.21.4\\BLClient.jar\" net.minecraft.client.main.Main";
        String lunarClient = "javaw.exe -cp lunar.jar com.moonsworth.lunar.genesis.Genesis --version 1.8.9";
        assertTrue(badlion.matcher(badlion189).find());
        assertFalse(badlion.matcher(badlionModern).find());
        assertFalse(badlion.matcher(lunarClient).find());
        assertTrue(lunar.matcher(lunarClient).find());
        assertFalse(lunar.matcher(badlion189).find());
    }

    @Test public void keepsNativeArgumentsSeparateWhenPathsContainSpacesAndShellCharacters() {
        Path executable = Paths.get("build", "Launcher (beta)", "myah-native-loader.exe");
        Path agent = Paths.get("build", "Agent & test.jar");
        Path mod = Paths.get("build", "Myah (beta).jar");
        assertEquals(Arrays.asList(executable.toAbsolutePath().toString(), "123", agent.toAbsolutePath().toString(),
            "--mod", mod.toAbsolutePath().toString()), NativeLunarLauncher.command(executable, "123", agent, "--mod", mod));
    }

    @Test public void rejectsDisabledHooksEvenWhenCoreInitializationWasSuccessful() {
        NativeLunarLauncher.requireHealthy("myah.lunar.active: true\nmyah.lunar.events: ready\nmyah.lunar.ticks: 40\n");
        assertEquals(40L, NativeLunarLauncher.ticks("myah.lunar.ticks: 40\n"));
        assertEquals(-1L, NativeLunarLauncher.ticks("myah.lunar.ticks: unset\n"));
        for (String report : new String[] {"myah.lunar.active: true\nmyah.lunar.events: disabled\n",
            "myah.lunar.active: false\nmyah.lunar.events: ready\n", "prefix myah.lunar.active: true\nmyah.lunar.events: ready\n"}) {
            try { NativeLunarLauncher.requireHealthy(report); fail("Unhealthy bridge must not be confirmed"); }
            catch (IllegalArgumentException expected) { }
        }
    }

    @Test public void requiresOneCompleteNativeBundleAndDoesNotMixReleaseArtifacts() throws Exception {
        Path root = temporary.getRoot().toPath();
        assertFalse(NativeLunarLauncher.available(root));
        write(root.resolve("myah-native-loader.exe"), "exe");
        assertFalse(NativeLunarLauncher.available(root));
        write(root.resolve("myah-native-agent.dll"), "dll");
        assertTrue(NativeLunarLauncher.available(root));
        Path first = write(root.resolve("myah-lunar-1.8.9-a.jar"), "a");
        write(root.resolve("myah-lunar-1.8.9-a-sources.jar"), "source");
        assertEquals(first, NativeLunarLauncher.bundled(root, "myah-lunar-1.8.9-*.jar", "Lunar build"));
        write(root.resolve("myah-lunar-1.8.9-b.jar"), "b");
        try { NativeLunarLauncher.bundled(root, "myah-lunar-1.8.9-*.jar", "Lunar build"); fail("Mixed release directories must be rejected"); }
        catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("Multiple")); }
    }

    @Test public void installsIntoLunarForgeFoldersAndReplacesOnlyOldMyahBuilds() throws Exception {
        Path root = temporary.getRoot().toPath();
        Path first = Files.createDirectories(root.resolve("profiles/1.8/mods/forge-1.8.9"));
        Path second = Files.createDirectories(root.resolve("profiles/pvp/mods/forge-1.8.9"));
        Files.createDirectories(root.resolve("profiles/1.20/mods/fabric-1.20"));
        Files.write(first.resolve("myah-1.8.9-old (beta).jar"), new byte[] {1});
        Files.write(first.resolve("myah-1.8.9-old-sources.jar"), new byte[] {1});
        Files.write(first.resolve("other-mod.jar"), new byte[] {2});
        Path mod = write(root.resolve("myah-1.8.9-new (beta).jar"), "new");

        List<Path> installed = MyahLauncher.installIntoLunar(root, mod);

        assertEquals(2, installed.size());
        assertEquals("new", read(first.resolve("myah-1.8.9-new (beta).jar")));
        assertEquals("new", read(second.resolve("myah-1.8.9-new (beta).jar")));
        assertFalse(Files.exists(first.resolve("myah-1.8.9-old (beta).jar")));
        assertFalse(Files.exists(first.resolve("myah-1.8.9-old-sources.jar")));
        assertTrue(Files.exists(first.resolve("other-mod.jar")));
        assertFalse(Files.exists(root.resolve("profiles/1.20/mods/fabric-1.20/myah-1.8.9-new (beta).jar")));
        assertEquals(installed, MyahLauncher.installIntoLunar(root, mod));
    }

    @Test public void createsTheDefaultLunarForgeFolderWhenNoneExists() throws Exception {
        Path root = temporary.getRoot().toPath();
        Files.createDirectories(root.resolve("profiles/1.8"));
        Path mod = write(root.resolve("myah-1.8.9-a.jar"), "a");
        assertEquals("a", read(MyahLauncher.installIntoLunar(root, mod).get(0)));
        assertTrue(Files.isDirectory(root.resolve("profiles/1.8/mods/forge-1.8.9")));
    }

    @Test(expected = IllegalArgumentException.class) public void reportsMissingLunarInstall() throws Exception {
        Path root = temporary.getRoot().toPath();
        MyahLauncher.installIntoLunar(root.resolve("missing"), write(root.resolve("myah-1.8.9-a.jar"), "a"));
    }

    private static Path write(Path path, String text) throws Exception {
        return Files.write(path, text.getBytes(StandardCharsets.UTF_8));
    }

    private static String read(Path path) throws Exception {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }
}
