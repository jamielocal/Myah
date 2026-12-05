package dev.myah.compat.lunar;

import dev.myah.attach.LunarHookRelay;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.entity.AbstractClientPlayer;
import org.junit.After;
import org.junit.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import static org.junit.Assert.*;

public final class LunarGameplayBridgeTest implements Opcodes {
    @After public void disconnect() { LunarHookRelay.connect(null); }

    @Test public void restoresCameraOnNormalAndExceptionalMethodExit() throws Exception {
        String name = "myah/test/GameplayCamera";
        byte[] original = fixture(name, "orientCamera", "(F)V", true);
        Set<String> applied = new HashSet<String>();
        byte[] patched = LunarGameplayBridge.patch("net/minecraft/client/renderer/EntityRenderer", original, getClass().getClassLoader(), applied);
        assertTrue(applied.contains("camera"));
        assertNull(LunarGameplayBridge.patch("net/minecraft/client/renderer/EntityRenderer", patched, getClass().getClassLoader(), new HashSet<String>()));
        Object instance = new FixtureLoader().define(patched).newInstance();
        List<String> events = new ArrayList<String>();
        LunarHookRelay.connect((event, arguments) -> {
            events.add(event);
            if (event.endsWith("Pre")) { assertSame(instance, arguments[0]); assertEquals(.25F, (Float) arguments[1], 0F); }
            return null;
        });
        Method camera = instance.getClass().getMethod("orientCamera", float.class);
        camera.invoke(instance, .25F);
        instance.getClass().getField("fail").setBoolean(null, true);
        try { camera.invoke(instance, .25F); fail("Fixture must throw"); }
        catch (InvocationTargetException expected) { assertTrue(expected.getCause() instanceof IllegalStateException); }
        assertEquals(Arrays.asList("gameplayCameraPre", "gameplayCameraPost", "gameplayCameraPre", "gameplayCameraPost"), events);
    }

    @Test public void canceledHandsDoNotRenderAndArgumentsRetainTheirValues() throws Exception {
        byte[] original = fixture("myah/test/GameplayHand", "renderHand", "(FI)V", false);
        byte[] patched = LunarGameplayBridge.patch("net/minecraft/client/renderer/EntityRenderer", original, getClass().getClassLoader(), new HashSet<String>());
        Object instance = new FixtureLoader().define(patched).newInstance();
        Method hand = instance.getClass().getMethod("renderHand", float.class, int.class);
        LunarHookRelay.connect((event, arguments) -> {
            assertEquals("gameplayHandPre", event);
            assertSame(instance, arguments[0]); assertEquals(.5F, (Float) arguments[1], 0F); assertEquals(2, arguments[2]);
            return Boolean.TRUE;
        });
        hand.invoke(instance, .5F, 2);
        assertEquals(0, instance.getClass().getField("calls").getInt(null));
        LunarHookRelay.connect(null);
        hand.invoke(instance, .5F, 2);
        assertEquals(1, instance.getClass().getField("calls").getInt(null));
    }

    @Test public void playerCancellationAndExceptionalCleanupPreserveVanillaBody() throws Exception {
        String descriptor = "(Lnet/minecraft/client/entity/AbstractClientPlayer;DDDFF)V";
        byte[] original = fixture("myah/test/GameplayPlayer", "doRender", descriptor, true);
        byte[] patched = LunarGameplayBridge.patch("net/minecraft/client/renderer/entity/RenderPlayer", original, getClass().getClassLoader(), new HashSet<String>());
        Object instance = new FixtureLoader().define(patched).newInstance();
        Method render = instance.getClass().getMethod("doRender", AbstractClientPlayer.class, double.class, double.class, double.class, float.class, float.class);
        List<String> events = new ArrayList<String>();
        LunarHookRelay.connect((event, arguments) -> {
            events.add(event); assertEquals(6, arguments.length);
            assertEquals(1D, (Double) arguments[2], 0D); assertEquals(2D, (Double) arguments[3], 0D); assertEquals(3D, (Double) arguments[4], 0D);
            assertEquals(.75F, (Float) arguments[5], 0F);
            return Boolean.TRUE;
        });
        render.invoke(instance, null, 1D, 2D, 3D, 90F, .75F);
        assertEquals(Arrays.asList("gameplayPlayerPre"), events);
        assertEquals(0, instance.getClass().getField("calls").getInt(null));
        events.clear();
        LunarHookRelay.connect((event, arguments) -> { events.add(event); return Boolean.FALSE; });
        instance.getClass().getField("fail").setBoolean(null, true);
        try { render.invoke(instance, null, 1D, 2D, 3D, 90F, .75F); fail("Fixture must throw"); }
        catch (InvocationTargetException expected) { assertTrue(expected.getCause() instanceof IllegalStateException); }
        assertEquals(Arrays.asList("gameplayPlayerPre", "gameplayPlayerPost"), events);
    }

    @Test public void nestedHandCaptureDoesNotDispatchAnotherEvent() throws Exception {
        java.lang.reflect.Field field = LunarGameplayBridge.class.getDeclaredField("handEvent");
        field.setAccessible(true);
        @SuppressWarnings("unchecked") ThreadLocal<Boolean> guard = (ThreadLocal<Boolean>) field.get(null);
        guard.set(Boolean.TRUE);
        try { assertEquals(Boolean.FALSE, LunarGameplayBridge.dispatch("gameplayHandPre", new Object[] {null, null, null})); }
        finally { guard.remove(); }
    }

    private static byte[] fixture(String name, String method, String descriptor, boolean canFail) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(V1_8, ACC_PUBLIC, name, null, "java/lang/Object", null);
        writer.visitField(ACC_PUBLIC | ACC_STATIC, "calls", "I", null, null).visitEnd();
        writer.visitField(ACC_PUBLIC | ACC_STATIC, "fail", "Z", null, null).visitEnd();
        MethodVisitor constructor = writer.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode(); constructor.visitVarInsn(ALOAD, 0); constructor.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        constructor.visitInsn(RETURN); constructor.visitMaxs(0, 0); constructor.visitEnd();
        MethodVisitor body = writer.visitMethod(ACC_PUBLIC, method, descriptor, null, null);
        body.visitCode();
        if (canFail) {
            body.visitFieldInsn(GETSTATIC, name, "fail", "Z"); Label proceed = new Label(); body.visitJumpInsn(IFEQ, proceed);
            body.visitTypeInsn(NEW, "java/lang/IllegalStateException"); body.visitInsn(DUP);
            body.visitMethodInsn(INVOKESPECIAL, "java/lang/IllegalStateException", "<init>", "()V", false); body.visitInsn(ATHROW); body.visitLabel(proceed);
        }
        body.visitFieldInsn(GETSTATIC, name, "calls", "I"); body.visitInsn(ICONST_1); body.visitInsn(IADD); body.visitFieldInsn(PUTSTATIC, name, "calls", "I");
        body.visitInsn(RETURN); body.visitMaxs(0, 0); body.visitEnd(); writer.visitEnd();
        return writer.toByteArray();
    }

    private static final class FixtureLoader extends ClassLoader {
        FixtureLoader() { super(LunarGameplayBridgeTest.class.getClassLoader()); }
        Class<?> define(byte[] bytes) { return defineClass(null, bytes, 0, bytes.length); }
    }
}
