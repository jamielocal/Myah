package dev.myah.compat.lunar;

import dev.myah.attach.LunarHookRelay;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.network.play.server.S02PacketChat;
import org.junit.After;
import org.junit.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import static org.junit.Assert.*;

public final class LunarEventBridgeTest implements Opcodes {
    @After public void disconnectRelay() { LunarHookRelay.connect(null); }

    @Test public void bracketsBothNormalTickReturnPathsWithoutDuplicatingHooks() throws Exception {
        String name = "myah/test/Tick";
        ClassWriter writer = fixture(name);
        writer.visitField(ACC_PUBLIC, "early", "Z", null, null).visitEnd();
        MethodVisitor tick = writer.visitMethod(ACC_PUBLIC, "runTick", "()V", null, null);
        tick.visitCode();
        tick.visitVarInsn(ALOAD, 0);
        tick.visitFieldInsn(GETFIELD, name, "early", "Z");
        Label normal = new Label();
        tick.visitJumpInsn(IFEQ, normal);
        tick.visitInsn(RETURN);
        tick.visitLabel(normal);
        increment(tick, name);
        finish(tick);
        writer.visitEnd();
        Set<String> applied = new HashSet<String>();
        byte[] patched = LunarEventBridge.patch("net/minecraft/client/Minecraft", writer.toByteArray(), applied);
        assertEquals(new HashSet<String>(Arrays.asList("tick")), applied);
        Set<String> repeated = new HashSet<String>();
        assertNull(LunarEventBridge.patch("net/minecraft/client/Minecraft", patched, repeated));
        assertTrue(repeated.contains("tick"));
        Object instance = new FixtureLoader().define(patched).newInstance();
        List<String> events = new ArrayList<String>();
        LunarHookRelay.connect((event, arguments) -> { events.add(event); return null; });
        instance.getClass().getMethod("runTick").invoke(instance);
        instance.getClass().getField("early").setBoolean(instance, true);
        instance.getClass().getMethod("runTick").invoke(instance);
        assertEquals(Arrays.asList("tickStart", "tickEnd", "tickStart", "tickEnd"), events);
        assertEquals(1, instance.getClass().getField("calls").getInt(null));
    }

    @Test public void canceledCommandsNeverReachTheOriginalMethod() throws Exception {
        Object instance = patchedBody("myah/test/Commands", "net/minecraft/client/entity/EntityPlayerSP",
            "sendChatMessage", "(Ljava/lang/String;)V");
        Method command = instance.getClass().getMethod("sendChatMessage", String.class);
        List<String> messages = new ArrayList<String>();
        LunarHookRelay.connect((event, arguments) -> {
            assertEquals("command", event);
            assertSame(instance, arguments[0]);
            messages.add((String) arguments[1]);
            return Boolean.valueOf("/myah gui".equals(arguments[1]));
        });
        command.invoke(instance, "/myah gui");
        command.invoke(instance, "/who");
        assertEquals(Arrays.asList("/myah gui", "/who"), messages);
        assertEquals(1, instance.getClass().getField("calls").getInt(null));
    }

    @Test public void guiCancellationPreservesOriginalActionsWhenAllowedOrDisconnected() throws Exception {
        Object instance = patchedBody("myah/test/Menu", "net/minecraft/client/gui/GuiMainMenu",
            "actionPerformed", "(Lnet/minecraft/client/gui/GuiButton;)V");
        Method action = instance.getClass().getMethod("actionPerformed", GuiButton.class);
        LunarHookRelay.connect((event, arguments) -> {
            assertEquals("guiActionPre", event);
            assertSame(instance, arguments[0]);
            return Boolean.TRUE;
        });
        action.invoke(instance, new Object[] {null});
        assertEquals(0, instance.getClass().getField("calls").getInt(null));
        LunarHookRelay.connect((event, arguments) -> Boolean.FALSE);
        action.invoke(instance, new Object[] {null});
        LunarHookRelay.connect(null);
        action.invoke(instance, new Object[] {null});
        assertEquals(2, instance.getClass().getField("calls").getInt(null));
    }

    @Test public void chatRunsOnlyAfterTheThreadQueueGuardAndSupportsCancellation() throws Exception {
        String queueName = "net/minecraft/network/PacketThreadUtil";
        ClassWriter queue = fixture(queueName);
        queue.visitField(ACC_PUBLIC | ACC_STATIC, "reject", "Z", null, null).visitEnd();
        MethodVisitor guard = queue.visitMethod(ACC_PUBLIC | ACC_STATIC, "checkThreadAndEnqueue", "()V", null, null);
        guard.visitCode();
        guard.visitFieldInsn(GETSTATIC, queueName, "reject", "Z");
        Label accepted = new Label();
        guard.visitJumpInsn(IFEQ, accepted);
        guard.visitTypeInsn(NEW, "java/lang/IllegalStateException");
        guard.visitInsn(DUP);
        guard.visitMethodInsn(INVOKESPECIAL, "java/lang/IllegalStateException", "<init>", "()V", false);
        guard.visitInsn(ATHROW);
        guard.visitLabel(accepted);
        finish(guard);
        queue.visitEnd();
        String name = "myah/test/Chat";
        ClassWriter handler = fixture(name);
        MethodVisitor chat = handler.visitMethod(ACC_PUBLIC, "handleChat", "(Lnet/minecraft/network/play/server/S02PacketChat;)V", null, null);
        chat.visitCode();
        chat.visitMethodInsn(INVOKESTATIC, queueName, "checkThreadAndEnqueue", "()V", false);
        increment(chat, name);
        finish(chat);
        handler.visitEnd();
        FixtureLoader loader = new FixtureLoader();
        Class<?> queueType = loader.define(queue.toByteArray());
        byte[] patched = LunarEventBridge.patch("net/minecraft/client/network/NetHandlerPlayClient", handler.toByteArray(), new HashSet<String>());
        Object instance = loader.define(patched).newInstance();
        Method receive = instance.getClass().getMethod("handleChat", S02PacketChat.class);
        int[] callbacks = {0};
        LunarHookRelay.connect((event, arguments) -> { callbacks[0]++; return arguments[0]; });
        queueType.getField("reject").setBoolean(null, true);
        try { receive.invoke(instance, new S02PacketChat()); fail("Queue guard must exit before rewriting chat"); }
        catch (InvocationTargetException expected) { assertTrue(expected.getCause() instanceof IllegalStateException); }
        assertEquals(0, callbacks[0]);
        queueType.getField("reject").setBoolean(null, false);
        receive.invoke(instance, new S02PacketChat());
        assertEquals(1, callbacks[0]);
        assertEquals(1, instance.getClass().getField("calls").getInt(null));
        LunarHookRelay.connect((event, arguments) -> null);
        receive.invoke(instance, new S02PacketChat());
        assertEquals(1, instance.getClass().getField("calls").getInt(null));
    }

    private static Object patchedBody(String name, String target, String method, String descriptor) throws Exception {
        ClassWriter writer = fixture(name);
        MethodVisitor body = writer.visitMethod(ACC_PUBLIC, method, descriptor, null, null);
        body.visitCode();
        increment(body, name);
        finish(body);
        writer.visitEnd();
        byte[] patched = LunarEventBridge.patch(target, writer.toByteArray(), new HashSet<String>());
        assertNotNull(patched);
        return new FixtureLoader().define(patched).newInstance();
    }

    @Test public void canceledMouseEventsSkipOnlyTheirOwnLoopBody() throws Exception {
        String mouseName = "org/lwjgl/input/Mouse", name = "myah/test/MouseLoop";
        ClassWriter mouse = fixture(mouseName);
        MethodVisitor next = mouse.visitMethod(ACC_PUBLIC | ACC_STATIC, "next", "()Z", null, null);
        next.visitCode(); increment(next, mouseName);
        next.visitFieldInsn(GETSTATIC, mouseName, "calls", "I"); next.visitInsn(ICONST_2);
        Label exhausted = new Label(); next.visitJumpInsn(IF_ICMPGT, exhausted);
        next.visitInsn(ICONST_1); next.visitInsn(IRETURN); next.visitLabel(exhausted);
        next.visitInsn(ICONST_0); next.visitInsn(IRETURN); next.visitMaxs(0, 0); next.visitEnd(); mouse.visitEnd();
        ClassWriter tick = fixture(name);
        MethodVisitor body = tick.visitMethod(ACC_PUBLIC, "runTick", "()V", null, null); body.visitCode();
        Label loop = new Label(), done = new Label(); body.visitLabel(loop);
        body.visitMethodInsn(INVOKESTATIC, mouseName, "next", "()Z", false); body.visitJumpInsn(IFEQ, done);
        increment(body, name); body.visitJumpInsn(GOTO, loop); body.visitLabel(done); finish(body); tick.visitEnd();
        FixtureLoader loader = new FixtureLoader(); loader.define(mouse.toByteArray());
        Object instance = loader.define(LunarEventBridge.patch("net/minecraft/client/Minecraft", tick.toByteArray(), new HashSet<String>())).newInstance();
        java.util.concurrent.atomic.AtomicInteger events = new java.util.concurrent.atomic.AtomicInteger();
        LunarHookRelay.connect((event, arguments) -> "mouseEvent".equals(event) && events.incrementAndGet() == 1);
        instance.getClass().getMethod("runTick").invoke(instance);
        assertEquals(2, events.get()); assertEquals(1, instance.getClass().getField("calls").getInt(null));
    }

    @Test public void debugTextMutatesTheReturnedListWithoutLosingVanillaWhenDisconnected() throws Exception {
        String name = "myah/test/DebugText";
        ClassWriter writer = fixture(name);
        MethodVisitor body = writer.visitMethod(ACC_PUBLIC, "getDebugInfoLeft", "()Ljava/util/List;", null, null);
        body.visitCode(); body.visitTypeInsn(NEW, "java/util/ArrayList"); body.visitInsn(DUP);
        body.visitMethodInsn(INVOKESPECIAL, "java/util/ArrayList", "<init>", "()V", false);
        body.visitInsn(ARETURN); body.visitMaxs(0, 0); body.visitEnd(); writer.visitEnd();
        Object instance = new FixtureLoader().define(LunarEventBridge.patch("net/minecraft/client/gui/GuiOverlayDebug", writer.toByteArray(), new HashSet<String>())).newInstance();
        LunarHookRelay.connect((event, arguments) -> {
            assertEquals("debugText", event);
            @SuppressWarnings("unchecked") List<String> lines = (List<String>) arguments[0];
            lines.add("modified"); return null;
        });
        assertEquals(Arrays.asList("modified"), instance.getClass().getMethod("getDebugInfoLeft").invoke(instance));
        LunarHookRelay.connect(null);
        assertTrue(((List<?>) instance.getClass().getMethod("getDebugInfoLeft").invoke(instance)).isEmpty());
    }

    @Test public void canceledBlockInteractionsReturnFalseWithoutExecutingVanilla() throws Exception {
        String name = "myah/test/Interact";
        String descriptor = "(Lnet/minecraft/client/entity/EntityPlayerSP;Lnet/minecraft/client/multiplayer/WorldClient;Lnet/minecraft/item/ItemStack;Lnet/minecraft/util/BlockPos;Lnet/minecraft/util/EnumFacing;Lnet/minecraft/util/Vec3;)Z";
        ClassWriter writer = fixture(name);
        MethodVisitor body = writer.visitMethod(ACC_PUBLIC, "onPlayerRightClick", descriptor, null, null);
        body.visitCode(); increment(body, name); body.visitInsn(ICONST_1); body.visitInsn(IRETURN);
        body.visitMaxs(0, 0); body.visitEnd(); writer.visitEnd();
        Object instance = new FixtureLoader().define(LunarEventBridge.patch("net/minecraft/client/multiplayer/PlayerControllerMP", writer.toByteArray(), new HashSet<String>())).newInstance();
        Method interact = instance.getClass().getDeclaredMethods()[0];
        LunarHookRelay.connect((event, arguments) -> Boolean.TRUE);
        assertEquals(Boolean.FALSE, interact.invoke(instance, new Object[6]));
        assertEquals(0, instance.getClass().getField("calls").getInt(null));
        LunarHookRelay.connect(null);
        assertEquals(Boolean.TRUE, interact.invoke(instance, new Object[6]));
        assertEquals(1, instance.getClass().getField("calls").getInt(null));
    }

    @Test public void nameFormattingCanReplaceAComponentAndPreservesItWhenDisconnected() throws Exception {
        String name = "myah/test/NameFormat", component = "Lnet/minecraft/util/IChatComponent;";
        ClassWriter writer = fixture(name);
        writer.visitField(ACC_PUBLIC, "name", component, null, null).visitEnd();
        MethodVisitor body = writer.visitMethod(ACC_PUBLIC, "getDisplayName", "()" + component, null, null);
        body.visitCode(); body.visitVarInsn(ALOAD, 0); body.visitFieldInsn(GETFIELD, name, "name", component);
        body.visitInsn(ARETURN); body.visitMaxs(0, 0); body.visitEnd(); writer.visitEnd();
        Object instance = new FixtureLoader().define(LunarEventBridge.patch("net/minecraft/entity/player/EntityPlayer", writer.toByteArray(), new HashSet<String>())).newInstance();
        Object original = new net.minecraft.util.ChatComponentText("original"), replaced = new net.minecraft.util.ChatComponentText("replacement");
        instance.getClass().getField("name").set(instance, original);
        LunarHookRelay.connect((event, arguments) -> { assertEquals("nameFormat", event); arguments[1] = replaced; return null; });
        assertSame(replaced, instance.getClass().getMethod("getDisplayName").invoke(instance));
        LunarHookRelay.connect(null);
        assertSame(original, instance.getClass().getMethod("getDisplayName").invoke(instance));
    }

    /** Badlion: obfuscated names, Java 6 class files whose verifier must not see a partial frame table. */
    @Test public void hooksObfuscatedJava6ClassesThroughTheRuntimeNameTable() throws Exception {
        dev.myah.compat.RuntimeMappings previous = dev.myah.compat.RuntimeMappings.replace(dev.myah.compat.RuntimeMappings.fromRows(Arrays.asList(
            "C\tbew\tnet/minecraft/client/entity/EntityPlayerSP",
            "M\tbew\te\t(Ljava/lang/String;)V\tsendChatMessage\tfunc_71165_d")));
        try {
            String name = "myah/test/ObfuscatedCommands";
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            writer.visit(V1_6, ACC_PUBLIC, name, null, "java/lang/Object", null);
            writer.visitField(ACC_PUBLIC | ACC_STATIC, "calls", "I", null, null).visitEnd();
            MethodVisitor constructor = writer.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
            constructor.visitCode();
            constructor.visitVarInsn(ALOAD, 0);
            constructor.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
            finish(constructor);
            MethodVisitor send = writer.visitMethod(ACC_PUBLIC, "e", "(Ljava/lang/String;)V", null, null);
            send.visitCode();
            increment(send, name);
            finish(send);
            writer.visitEnd();
            Set<String> applied = new HashSet<String>();
            byte[] patched = LunarEventBridge.patch("bew", writer.toByteArray(), applied);
            assertTrue(applied.contains("command"));
            org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(patched).accept(node, 0);
            for (Object method : node.methods) {
                for (org.objectweb.asm.tree.AbstractInsnNode instruction : ((org.objectweb.asm.tree.MethodNode) method).instructions.toArray()) {
                    assertFalse("Java 6 hooks must not carry hand-written frames", instruction instanceof org.objectweb.asm.tree.FrameNode);
                }
            }
            Object instance = new FixtureLoader().define(patched).newInstance();
            LunarHookRelay.connect((event, arguments) -> "/myah".equals(arguments[1]));
            Method command = instance.getClass().getMethod("e", String.class);
            command.invoke(instance, "/myah");
            assertEquals(0, instance.getClass().getField("calls").getInt(null));
            command.invoke(instance, "hello");
            assertEquals(1, instance.getClass().getField("calls").getInt(null));

            // With the game's loader, Java 6 hooks get a complete recomputed frame table instead.
            byte[] framed = LunarEventBridge.patch("bew", writer.toByteArray(), new HashSet<String>(), getClass().getClassLoader());
            org.objectweb.asm.tree.ClassNode framedNode = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(framed).accept(framedNode, 0);
            boolean hasFrames = false;
            for (Object method : framedNode.methods) {
                for (org.objectweb.asm.tree.AbstractInsnNode instruction : ((org.objectweb.asm.tree.MethodNode) method).instructions.toArray()) {
                    hasFrames |= instruction instanceof org.objectweb.asm.tree.FrameNode;
                }
            }
            assertTrue("Recomputed Java 6 hooks must carry a frame table", hasFrames);
            Object framedInstance = new FixtureLoader().define(framed).newInstance();
            framedInstance.getClass().getMethod("e", String.class).invoke(framedInstance, "/myah");
            framedInstance.getClass().getMethod("e", String.class).invoke(framedInstance, "hello");
            assertEquals(1, framedInstance.getClass().getField("calls").getInt(null));
        } finally {
            dev.myah.compat.RuntimeMappings.replace(previous);
        }
    }

    /**
     * Badlion's agent writes a full frame with no locals right before {@code return}. A hook that reloads
     * the partial-ticks parameter there only verifies once frames are recomputed from the data flow.
     */
    @Test public void recomputesBadlionFramesThatDropLocalsBeforeReturn() throws Exception {
        dev.myah.compat.RuntimeMappings previous = dev.myah.compat.RuntimeMappings.replace(dev.myah.compat.RuntimeMappings.fromRows(Arrays.asList(
            "C\tbfk\tnet/minecraft/client/renderer/EntityRenderer",
            "M\tbfk\ta\t(FJ)V\tupdateCameraAndRender\tfunc_181560_a")));
        try {
            String name = "myah/test/BadlionRenderer";
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            writer.visit(V1_8, ACC_PUBLIC, name, null, "java/lang/Object", null);
            writer.visitField(ACC_PUBLIC | ACC_STATIC, "calls", "I", null, null).visitEnd();
            MethodVisitor constructor = writer.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
            constructor.visitCode();
            constructor.visitVarInsn(ALOAD, 0);
            constructor.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
            finish(constructor);
            MethodVisitor render = writer.visitMethod(ACC_PUBLIC, "a", "(FJ)V", null, null);
            render.visitCode();
            render.visitVarInsn(LLOAD, 2);
            render.visitInsn(LCONST_0);
            render.visitInsn(LCMP);
            Label tail = new Label();
            render.visitJumpInsn(IFEQ, tail);
            increment(render, name);
            render.visitLabel(tail);
            render.visitFrame(F_FULL, 0, new Object[0], 0, new Object[0]);
            increment(render, name);
            finish(render);
            writer.visitEnd();

            byte[] kept = LunarEventBridge.patch("bfk", writer.toByteArray(), new HashSet<String>());
            try {
                new FixtureLoader().define(kept).newInstance();
                fail("Keeping Badlion's frame must reproduce the live VerifyError");
            } catch (VerifyError expected) { }

            byte[] patched = LunarEventBridge.patch("bfk", writer.toByteArray(), new HashSet<String>(), getClass().getClassLoader());
            Object instance = new FixtureLoader().define(patched).newInstance();
            List<Object> partials = new ArrayList<Object>();
            LunarHookRelay.connect((event, arguments) -> { if ("menuPost".equals(event)) partials.add(arguments[0]); return null; });
            instance.getClass().getMethod("a", float.class, long.class).invoke(instance, 0.25F, 1L);
            assertEquals(Arrays.<Object>asList(0.25F), partials);
            assertEquals(2, instance.getClass().getField("calls").getInt(null));
        } finally {
            dev.myah.compat.RuntimeMappings.replace(previous);
        }
    }

    private static ClassWriter fixture(String name) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(V1_8, ACC_PUBLIC, name, null, "java/lang/Object", null);
        writer.visitField(ACC_PUBLIC | ACC_STATIC, "calls", "I", null, null).visitEnd();
        MethodVisitor constructor = writer.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(ALOAD, 0);
        constructor.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        finish(constructor);
        return writer;
    }

    private static void increment(MethodVisitor method, String owner) {
        method.visitFieldInsn(GETSTATIC, owner, "calls", "I");
        method.visitInsn(ICONST_1);
        method.visitInsn(IADD);
        method.visitFieldInsn(PUTSTATIC, owner, "calls", "I");
    }

    private static void finish(MethodVisitor method) { method.visitInsn(RETURN); method.visitMaxs(0, 0); method.visitEnd(); }

    private static final class FixtureLoader extends ClassLoader {
        FixtureLoader() { super(LunarEventBridgeTest.class.getClassLoader()); }
        Class<?> define(byte[] bytes) { return defineClass(null, bytes, 0, bytes.length); }
    }
}
