package dev.myah.attach;

import java.nio.file.Paths;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public final class MyahLauncherTest {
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
            {"--pid", "0"}, {"--instance"}, {"--client", "lunar"}, {"--launch", "oneclient"},
            {"--pid", "100", "--pid", "200"}}) {
            try { MyahLauncher.Options.parse(arguments); fail(Arrays.toString(arguments)); }
            catch (IllegalArgumentException expected) { }
        }
    }

    @Test public void recognizesGameEntryPointsWithoutSelectingOtherJavaApplications() {
        assertTrue(MyahLauncher.gameEntryPoint("org.prismlauncher.EntryPoint"));
        assertTrue(MyahLauncher.gameEntryPoint("net.fabricmc.loader.impl.launch.knot.KnotClient"));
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
}
