package dev.myah.compat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Translates Myah's MCP-named strings (reflection names and bytecode-hook targets) for clients that run
 * vanilla's obfuscated names, such as Badlion. Only the notch-remapped build embeds the table; everywhere
 * else (Forge, OneClient, Lunar) every method returns its input unchanged.
 */
public final class RuntimeMappings {
    static final String RESOURCE = "/assets/myah/mappings/runtime-names.tsv";
    private static volatile RuntimeMappings instance;

    private final Map<String, String> runtimeToMcpClass = new HashMap<String, String>();
    private final Map<String, String> mcpToRuntimeClass = new HashMap<String, String>();
    /** runtimeOwner/runtimeName+runtimeDesc → MCP name. */
    private final Map<String, String> mcpMethods = new HashMap<String, String>();
    /** runtimeOwner/(MCP or SRG name) → runtime field name. */
    private final Map<String, String> runtimeFields = new HashMap<String, String>();
    /** runtimeOwner/(MCP or SRG name) → runtime name + runtime descriptor pairs. */
    private final Map<String, List<String[]>> runtimeMethods = new HashMap<String, List<String[]>>();
    private final boolean active;

    RuntimeMappings(List<String> rows) {
        for (String row : rows) {
            String[] parts = row.split("\t", -1);
            if ("C".equals(parts[0]) && parts.length >= 3) {
                runtimeToMcpClass.put(parts[1], parts[2]);
                mcpToRuntimeClass.put(parts[2], parts[1]);
            } else if ("F".equals(parts[0]) && parts.length >= 5) {
                runtimeFields.put(parts[1] + "/" + parts[3], parts[2]);
                if (!parts[4].isEmpty()) runtimeFields.put(parts[1] + "/" + parts[4], parts[2]);
            } else if ("M".equals(parts[0]) && parts.length >= 6) {
                mcpMethods.put(parts[1] + "/" + parts[2] + parts[3], parts[4]);
                addMethod(parts[1] + "/" + parts[4], parts[2], parts[3]);
                if (!parts[5].isEmpty() && !parts[5].equals(parts[4])) addMethod(parts[1] + "/" + parts[5], parts[2], parts[3]);
            }
        }
        active = !runtimeToMcpClass.isEmpty();
    }

    private void addMethod(String key, String name, String descriptor) {
        List<String[]> candidates = runtimeMethods.get(key);
        if (candidates == null) runtimeMethods.put(key, candidates = new ArrayList<String[]>());
        candidates.add(new String[] {name, descriptor});
    }

    public static RuntimeMappings get() {
        RuntimeMappings current = instance;
        if (current != null) return current;
        synchronized (RuntimeMappings.class) {
            if (instance == null) instance = new RuntimeMappings(load());
            return instance;
        }
    }

    /** Builds a table from {@code runtime-names.tsv} rows. */
    public static RuntimeMappings fromRows(List<String> rows) { return new RuntimeMappings(rows); }

    /** Swaps the process-wide table and returns the previous one. Test seam; production code never calls it. */
    public static synchronized RuntimeMappings replace(RuntimeMappings next) {
        RuntimeMappings previous = get();
        instance = next;
        return previous;
    }

    private static List<String> load() {
        InputStream input = RuntimeMappings.class.getResourceAsStream(RESOURCE);
        if (input == null) return Collections.emptyList();
        List<String> rows = new ArrayList<String>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) rows.add(line);
        } catch (IOException unreadable) {
            throw new IllegalStateException("The runtime name table could not be read", unreadable);
        }
        return rows;
    }

    /** True only in the notch-remapped build. */
    public boolean active() { return active; }

    /** MCP internal class name → the name the running client uses. */
    public String runtimeClass(String mcpInternal) {
        String mapped = mcpToRuntimeClass.get(mcpInternal);
        return mapped == null ? mcpInternal : mapped;
    }

    /** Running client's internal class name → MCP name. */
    public String mcpClass(String runtimeInternal) {
        String mapped = runtimeToMcpClass.get(runtimeInternal);
        return mapped == null ? runtimeInternal : mapped;
    }

    /** MCP name of a method declared on {@code runtimeOwner}, given its runtime name and descriptor. */
    public String mcpMethod(String runtimeOwner, String runtimeName, String runtimeDescriptor) {
        String mapped = mcpMethods.get(runtimeOwner + "/" + runtimeName + runtimeDescriptor);
        return mapped == null ? runtimeName : mapped;
    }

    /** Rewrites every class reference in a runtime descriptor to its MCP name. */
    public String mcpDescriptor(String runtimeDescriptor) {
        if (!active) return runtimeDescriptor;
        StringBuilder out = new StringBuilder(runtimeDescriptor.length() + 32);
        for (int index = 0; index < runtimeDescriptor.length(); index++) {
            char next = runtimeDescriptor.charAt(index);
            out.append(next);
            if (next != 'L') continue;
            int end = runtimeDescriptor.indexOf(';', index);
            out.append(mcpClass(runtimeDescriptor.substring(index + 1, end))).append(';');
            index = end;
        }
        return out.toString();
    }

    /** Runtime name of a field on {@code owner} given its MCP or SRG name; unknown names pass through. */
    public String runtimeField(Class<?> owner, String name) {
        if (!active) return name;
        String mapped = runtimeFields.get(internal(owner) + "/" + name);
        return mapped == null ? name : mapped;
    }

    /**
     * Runtime name of a method on {@code owner} given its MCP or SRG name and parameter types; unknown
     * names pass through.
     */
    public String runtimeMethod(Class<?> owner, String name, Class<?>... parameters) {
        if (!active) return name;
        List<String[]> candidates = runtimeMethods.get(internal(owner) + "/" + name);
        if (candidates == null) return name;
        StringBuilder prefix = new StringBuilder("(");
        for (Class<?> parameter : parameters) prefix.append(org.objectweb.asm.Type.getDescriptor(parameter));
        prefix.append(')');
        for (String[] candidate : candidates) if (candidate[1].startsWith(prefix.toString())) return candidate[0];
        return name;
    }

    private static String internal(Class<?> type) { return type.getName().replace('.', '/'); }
}
