package dev.myah.attach;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import org.junit.Test;
import static org.junit.Assert.*;

public final class LunarLoaderTest {
    @Test public void isolatesMyahTypesWhileSharingJavaAndTheSystemRelay() throws Exception {
        Path jar = Files.createTempFile("myah-lunar-child", ".jar");
        String resource = "dev/myah/core/ExpiringCache.class";
        try {
            try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar));
                 InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
                assertNotNull(input);
                output.putNextEntry(new JarEntry(resource));
                byte[] buffer = new byte[4096];
                for (int count; (count = input.read(buffer)) != -1;) output.write(buffer, 0, count);
                output.closeEntry();
            }
            try (LunarClassLoader loader = new LunarClassLoader(jar.toUri().toURL(), getClass().getClassLoader())) {
                Class<?> isolated = loader.loadClass("dev.myah.core.ExpiringCache");
                assertSame(loader, isolated.getClassLoader());
                assertNotSame(dev.myah.core.ExpiringCache.class, isolated);
                assertSame(String.class, loader.loadClass("java.lang.String"));
                assertSame(LunarHookRelay.class, loader.loadClass(LunarHookRelay.class.getName()));
            }
        } finally { Files.deleteIfExists(jar); }
    }

    @Test public void acceptsTheMarkedPlainLunarRuntimeAsADistinctArtifact() throws Exception {
        Path jar = Files.createTempFile("myah-lunar-runtime", ".jar");
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().putValue("Myah-Runtime", "lunar-mcp");
        try {
            try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar), manifest)) {
                for (String name : new String[] {"mcmod.info", "dev/myah/core/LunarBootstrap.class"}) {
                    output.putNextEntry(new JarEntry(name)); output.closeEntry();
                }
            }
            assertTrue(RuntimeAgent.isLunarJar(jar));
            assertEquals(jar.toRealPath(), AttachLauncher.validateMod(jar.toString()));
        } finally { Files.deleteIfExists(jar); }
    }

    @Test public void routesTheBadlionRuntimeThroughTheIsolatedLoader() throws Exception {
        Path jar = Files.createTempFile("myah-badlion-runtime", ".jar");
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().putValue("Myah-Runtime", RuntimeAgent.BADLION_RUNTIME);
        try {
            try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar), manifest)) {
                for (String name : new String[] {"mcmod.info", "dev/myah/core/LunarBootstrap.class"}) {
                    output.putNextEntry(new JarEntry(name)); output.closeEntry();
                }
            }
            assertEquals(RuntimeAgent.BADLION_RUNTIME, RuntimeAgent.runtimeLabel(jar));
            assertTrue(RuntimeAgent.isLunarJar(jar));
        } finally { Files.deleteIfExists(jar); }
    }

    @Test public void findsMinecraftOnlyUnderTheNamesItsClientUses() {
        assertNull(RuntimeAgent.gameMinecraft(new Class<?>[] {String.class}));
        assertSame(net.minecraft.client.Minecraft.class, RuntimeAgent.gameMinecraft(new Class<?>[] {net.minecraft.client.Minecraft.class}));
        assertFalse(RuntimeAgent.isBadlion(new Class<?>[] {String.class, net.minecraft.client.Minecraft.class}));
        assertFalse(RuntimeAgent.isLaunchClassLoader(getClass().getClassLoader()));
        assertTrue(RuntimeAgent.isBadlionGameLoader(ClassLoader.getSystemClassLoader()));
        assertFalse(RuntimeAgent.isBadlionGameLoader(null));
    }

    @Test public void disconnectedHooksPreserveVanillaChatAndGuiButtons() {
        LunarHookRelay.connect(null);
        Object packet = new Object();
        assertSame(packet, LunarHookRelay.rewrite("chat", new Object[] {packet}));
        assertFalse(LunarHookRelay.cancel("command", new Object[] {new Object(), "/hello"}));
        Screen screen = new Screen();
        Object button = new Object();
        LunarHookRelay.fire("guiAction", new Object[] {screen, button});
        assertSame(button, screen.clicked);
    }

    private static final class Screen {
        Object clicked;
        private void actionPerformed(Object button) { clicked = button; }
    }
}
