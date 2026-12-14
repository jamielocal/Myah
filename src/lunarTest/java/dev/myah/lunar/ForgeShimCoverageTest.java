package dev.myah.lunar;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Plain Lunar has no Forge, so every Forge type Myah's classes mention must come from the shim.
 * The runtime agent link-checks each class on attach; one missing type aborts the whole connection.
 */
public final class ForgeShimCoverageTest {
    private static final Pattern FORGE_TYPE = Pattern.compile("net/minecraftforge/[A-Za-z0-9_/$]+");

    @Test public void shimProvidesEveryForgeTypeReferencedByMyah() throws IOException {
        List<File> shimRoots = roots("myah.lunarClasses");
        Set<String> missing = new TreeSet<String>();
        for (File root : roots("myah.mainClasses")) {
            File myah = new File(root, "dev/myah");
            for (File type : classFiles(myah, new ArrayList<File>())) {
                if (excludedFromLunarJar(root.toPath().relativize(type.toPath()).toString().replace('\\', '/'))) continue;
                String bytes = new String(Files.readAllBytes(type.toPath()), StandardCharsets.ISO_8859_1);
                Matcher matcher = FORGE_TYPE.matcher(bytes);
                while (matcher.find()) {
                    String name = matcher.group();
                    if (!provided(shimRoots, name)) {
                        missing.add(name + " <- " + root.toPath().relativize(type.toPath()));
                    }
                }
            }
        }
        assertTrue("Forge types missing from the Lunar shim:\n" + String.join("\n", missing), missing.isEmpty());
    }

    /** Mirrors the excludes of build.gradle's lunarRuntimeJar task: Forge-only entry points never shipped to Lunar. */
    private static boolean excludedFromLunarJar(String path) {
        return path.equals("dev/myah/MyahMod.class") || path.startsWith("dev/myah/core/RuntimeBootstrap")
            || path.startsWith("dev/myah/core/ForgeRuntimeEventRegistration");
    }

    private static boolean provided(List<File> roots, String name) {
        for (File root : roots) if (new File(root, name + ".class").isFile()) return true;
        return false;
    }

    private static List<File> roots(String property) {
        String path = System.getProperty(property);
        assertNotNull(property + " must be set by the lunarTest task", path);
        List<File> roots = new ArrayList<File>();
        for (String entry : path.split(File.pathSeparator)) if (new File(entry).isDirectory()) roots.add(new File(entry));
        assertFalse(property + " has no class directories", roots.isEmpty());
        return roots;
    }

    private static List<File> classFiles(File directory, List<File> found) {
        File[] children = directory.listFiles();
        if (children == null) return found;
        for (File child : children) {
            if (child.isDirectory()) classFiles(child, found);
            else if (child.getName().endsWith(".class")) found.add(child);
        }
        return found;
    }
}
