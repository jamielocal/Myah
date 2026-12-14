package dev.myah.compat;

import java.util.Arrays;
import java.util.Collections;
import net.minecraft.client.Minecraft;
import org.junit.Test;
import static org.junit.Assert.*;

public final class RuntimeMappingsTest {
    private static final RuntimeMappings BADLION = RuntimeMappings.fromRows(Arrays.asList(
        "C\tave\tnet/minecraft/client/Minecraft",
        "C\tbdb\tnet/minecraft/client/multiplayer/WorldClient",
        "F\tave\tf\ttheWorld\tfield_71441_e",
        "M\tave\ts\t()V\trunTick\tfunc_71407_l",
        "M\tave\ta\t(Lbdb;)V\tloadWorld\tfunc_71403_a",
        "M\tave\ta\t(Lbdb;Ljava/lang/String;)V\tloadWorld\tfunc_71353_a"));

    @Test public void passesEveryNameThroughWithoutATable() {
        RuntimeMappings identity = RuntimeMappings.fromRows(Collections.<String>emptyList());
        assertFalse(identity.active());
        assertEquals("net/minecraft/client/Minecraft", identity.mcpClass("net/minecraft/client/Minecraft"));
        assertEquals("(Lave;)V", identity.mcpDescriptor("(Lave;)V"));
        assertEquals("theWorld", identity.runtimeField(Minecraft.class, "theWorld"));
        assertEquals("runTick", identity.runtimeMethod(Minecraft.class, "runTick"));
    }

    @Test public void translatesObfuscatedClassesMethodsAndDescriptorsToMcp() {
        assertTrue(BADLION.active());
        assertEquals("net/minecraft/client/Minecraft", BADLION.mcpClass("ave"));
        assertEquals("ave", BADLION.runtimeClass("net/minecraft/client/Minecraft"));
        assertEquals("runTick", BADLION.mcpMethod("ave", "s", "()V"));
        assertEquals("unknown", BADLION.mcpMethod("ave", "unknown", "()V"));
        assertEquals("(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V",
            BADLION.mcpDescriptor("(Lbdb;Ljava/lang/String;)V"));
        assertEquals("[Lnet/minecraft/client/Minecraft;", BADLION.mcpDescriptor("[Lave;"));
    }

    @Test public void resolvesReflectionNamesFromMcpOrSrg() throws Exception {
        Class<?> obfuscated = new ClassLoader() {
            Class<?> define() {
                org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
                writer.visit(org.objectweb.asm.Opcodes.V1_6, org.objectweb.asm.Opcodes.ACC_PUBLIC, "ave", null, "java/lang/Object", null);
                writer.visitEnd();
                byte[] bytes = writer.toByteArray();
                return defineClass("ave", bytes, 0, bytes.length);
            }
        }.define();
        assertEquals("f", BADLION.runtimeField(obfuscated, "theWorld"));
        assertEquals("f", BADLION.runtimeField(obfuscated, "field_71441_e"));
        assertEquals("s", BADLION.runtimeMethod(obfuscated, "func_71407_l"));
        assertEquals("notMapped", BADLION.runtimeField(obfuscated, "notMapped"));
    }

    @Test public void picksTheOverloadWhoseParametersMatch() {
        RuntimeMappings overloads = RuntimeMappings.fromRows(Arrays.asList(
            "C\tave\tnet/minecraft/client/Minecraft",
            "M\tjava/lang/String\ta\t(I)V\tpick\t",
            "M\tjava/lang/String\tb\t(Ljava/lang/String;)V\tpick\t"));
        assertEquals("a", overloads.runtimeMethod(String.class, "pick", int.class));
        assertEquals("b", overloads.runtimeMethod(String.class, "pick", String.class));
        assertEquals("pick", overloads.runtimeMethod(String.class, "pick", long.class));
    }
}
