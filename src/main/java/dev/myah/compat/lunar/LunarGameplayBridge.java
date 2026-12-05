package dev.myah.compat.lunar;

import dev.myah.core.MyahCore;
import dev.myah.debug.MyahLog;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.common.MinecraftForge;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Render-only adapters for the exposed camera, cosmetics and first-person modules. */
public final class LunarGameplayBridge implements ClassFileTransformer {
    private static final String RELAY = "dev/myah/attach/LunarHookRelay";
    private static final String RENDERER = "net/minecraft/client/renderer/EntityRenderer";
    private static final String PLAYER = "net/minecraft/client/renderer/entity/RenderPlayer";
    private static final Set<String> REQUIRED = new HashSet<String>(Arrays.asList("camera", "hand", "player"));
    private static final ThreadLocal<Boolean> handEvent = new ThreadLocal<Boolean>();
    private static final ThreadLocal<ArrayDeque<CameraState>> cameras = new ThreadLocal<ArrayDeque<CameraState>>() {
        @Override protected ArrayDeque<CameraState> initialValue() { return new ArrayDeque<CameraState>(); }
    };
    private static final Set<String> failures = Collections.synchronizedSet(new HashSet<String>());
    private static LunarGameplayBridge active;
    private final ClassLoader gameLoader;
    private final Set<String> applied = new HashSet<String>();

    private LunarGameplayBridge(ClassLoader gameLoader) { this.gameLoader = gameLoader; }

    public static synchronized void install(Instrumentation instrumentation) throws Exception {
        if (active != null) return;
        Class<?>[] targets = {EntityRenderer.class, RenderPlayer.class};
        if (!instrumentation.isRetransformClassesSupported()) throw new IllegalStateException("Gameplay hooks require retransformation");
        for (Class<?> type : targets) if (!instrumentation.isModifiableClass(type)) {
            throw new IllegalStateException("A gameplay render class cannot be transformed");
        }
        LunarGameplayBridge candidate = new LunarGameplayBridge(Minecraft.class.getClassLoader());
        instrumentation.addTransformer(candidate, true);
        try {
            instrumentation.retransformClasses(targets);
            if (!candidate.applied.containsAll(REQUIRED)) throw new IllegalStateException("A required gameplay render hook was not found");
            active = candidate;
            failures.clear();
            System.clearProperty("myah.lunar.gameplayFailure");
            System.setProperty("myah.lunar.gameplay", "ready");
        } catch (Exception | LinkageError failure) {
            instrumentation.removeTransformer(candidate);
            try { instrumentation.retransformClasses(targets); }
            catch (Exception | LinkageError cleanup) { failure.addSuppressed(cleanup); }
            throw failure;
        }
    }

    public static synchronized void uninstall(Instrumentation instrumentation) throws Exception {
        LunarGameplayBridge previous = active;
        active = null;
        System.setProperty("myah.lunar.gameplay", "stopped");
        if (previous != null) {
            instrumentation.removeTransformer(previous);
            instrumentation.retransformClasses(EntityRenderer.class, RenderPlayer.class);
        }
    }

    public static Object dispatch(String event, Object[] arguments) {
        try {
            if ("gameplayCameraPost".equals(event)) {
                ArrayDeque<CameraState> stack = cameras.get();
                if (!stack.isEmpty()) stack.pop().restore();
                if (stack.isEmpty()) cameras.remove();
            } else if ("gameplayCameraPre".equals(event)) {
                Minecraft minecraft = Minecraft.getMinecraft();
                Entity entity = minecraft.getRenderViewEntity();
                if (entity == null) return null;
                float partial = (Float) arguments[1];
                float yaw = entity.prevRotationYaw + (entity.rotationYaw - entity.prevRotationYaw) * partial;
                float pitch = entity.prevRotationPitch + (entity.rotationPitch - entity.prevRotationPitch) * partial;
                EntityViewRenderEvent.CameraSetup camera = new EntityViewRenderEvent.CameraSetup(
                    (EntityRenderer) arguments[0], entity, Blocks.air, partial, yaw, pitch, 0F);
                MinecraftForge.EVENT_BUS.post(camera);
                cameras.get().push(new CameraState(entity));
                entity.prevRotationYaw = entity.rotationYaw = camera.yaw;
                entity.prevRotationPitch = entity.rotationPitch = camera.pitch;
            } else if ("gameplayHandPre".equals(event)) {
                if (Boolean.TRUE.equals(handEvent.get())) return Boolean.FALSE;
                handEvent.set(Boolean.TRUE);
                try {
                    return MinecraftForge.EVENT_BUS.post(new RenderHandEvent(Minecraft.getMinecraft().renderGlobal,
                        (Float) arguments[1], (Integer) arguments[2]));
                } finally { handEvent.remove(); }
            } else if ("gameplayPlayerPre".equals(event) || "gameplayPlayerPost".equals(event)) {
                EntityPlayer player = (EntityPlayer) arguments[1];
                RenderPlayer renderer = (RenderPlayer) arguments[0];
                float partial = (Float) arguments[5];
                double x = (Double) arguments[2], y = (Double) arguments[3], z = (Double) arguments[4];
                return MinecraftForge.EVENT_BUS.post("gameplayPlayerPre".equals(event)
                    ? new RenderPlayerEvent.Pre(player, renderer, partial, x, y, z)
                    : new RenderPlayerEvent.Post(player, renderer, partial, x, y, z));
            }
        } catch (Throwable failure) {
            System.setProperty("myah.lunar.gameplayFailure", failure.getClass().getSimpleName() + ":" + event);
            if (failures.add(event)) MyahLog.info("Lunar gameplay hook failed after " + failure.getClass().getSimpleName() + " in " + event);
            if ("gameplayCameraPre".equals(event) && MyahCore.isAvailable()) MyahCore.get().freelook().reset();
        }
        return Boolean.FALSE;
    }

    private static final class CameraState {
        final Entity entity;
        final float yaw, previousYaw, pitch, previousPitch;
        CameraState(Entity entity) {
            this.entity = entity; yaw = entity.rotationYaw; previousYaw = entity.prevRotationYaw;
            pitch = entity.rotationPitch; previousPitch = entity.prevRotationPitch;
        }
        void restore() {
            entity.rotationYaw = yaw; entity.prevRotationYaw = previousYaw;
            entity.rotationPitch = pitch; entity.prevRotationPitch = previousPitch;
        }
    }

    @Override public byte[] transform(ClassLoader loader, String name, Class<?> type, ProtectionDomain domain, byte[] bytes) {
        return loader == gameLoader ? patch(name, bytes, gameLoader, applied) : null;
    }

    static byte[] patch(String name, byte[] bytes, final ClassLoader loader, Set<String> applied) {
        if (!RENDERER.equals(name) && !PLAYER.equals(name)) return null;
        ClassNode node = new ClassNode(Opcodes.ASM5);
        new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
        boolean changed = false;
        Set<String> changedHooks = new HashSet<String>();
        for (Object item : node.methods) {
            MethodNode method = (MethodNode) item;
            String hook = null;
            if (RENDERER.equals(name) && "orientCamera".equals(method.name) && "(F)V".equals(method.desc)) hook = "camera";
            if (RENDERER.equals(name) && "renderHand".equals(method.name) && "(FI)V".equals(method.desc)) hook = "hand";
            if (PLAYER.equals(name) && "doRender".equals(method.name)
                && "(Lnet/minecraft/client/entity/AbstractClientPlayer;DDDFF)V".equals(method.desc)) hook = "player";
            if (hook == null) continue;
            if (containsHook(method)) { applied.add(hook); continue; }
            if ("hand".equals(hook)) method.instructions.insert(cancellable("gameplayHandPre", 0, 1, 2));
            else if ("camera".equals(hook)) wrap(method, camera("gameplayCameraPre"), fire("gameplayCameraPost"));
            else wrap(method, cancellablePlayer(), player("gameplayPlayerPost"));
            changedHooks.add(hook);
            changed = true;
        }
        if (!changed) return null;
        ClassWriter output = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
            @Override protected String getCommonSuperClass(String left, String right) {
                try {
                    Class<?> a = Class.forName(left.replace('/', '.'), false, loader);
                    Class<?> b = Class.forName(right.replace('/', '.'), false, loader);
                    if (a.isAssignableFrom(b)) return left;
                    if (b.isAssignableFrom(a)) return right;
                    if (a.isInterface() || b.isInterface()) return "java/lang/Object";
                    do { a = a.getSuperclass(); } while (!a.isAssignableFrom(b));
                    return a.getName().replace('.', '/');
                } catch (ClassNotFoundException failure) { throw new IllegalStateException("Could not verify gameplay hook frames", failure); }
            }
        };
        node.accept(output);
        byte[] transformed = output.toByteArray();
        applied.addAll(changedHooks);
        return transformed;
    }

    private static boolean containsHook(MethodNode method) {
        for (AbstractInsnNode instruction = method.instructions.getFirst(); instruction != null; instruction = instruction.getNext()) {
            if (instruction instanceof LdcInsnNode && ((LdcInsnNode) instruction).cst instanceof String
                && ((String) ((LdcInsnNode) instruction).cst).startsWith("gameplay")) return true;
        }
        return false;
    }

    private static void wrap(MethodNode method, InsnList before, InsnList after) {
        LabelNode start = new LabelNode(), end = new LabelNode(), handler = new LabelNode();
        before.add(start);
        method.instructions.insert(before);
        for (AbstractInsnNode instruction = start.getNext(); instruction != null;) {
            AbstractInsnNode next = instruction.getNext();
            if (instruction.getOpcode() == Opcodes.RETURN) method.instructions.insertBefore(instruction, cloneInstructions(after));
            instruction = next;
        }
        method.instructions.add(end);
        method.instructions.add(handler);
        int exception = method.maxLocals++;
        method.instructions.add(new VarInsnNode(Opcodes.ASTORE, exception));
        method.instructions.add(cloneInstructions(after));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, exception));
        method.instructions.add(new InsnNode(Opcodes.ATHROW));
        method.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler, null));
    }

    private static InsnList cloneInstructions(InsnList instructions) {
        InsnList copy = new InsnList();
        java.util.Map<LabelNode, LabelNode> labels = new java.util.HashMap<LabelNode, LabelNode>();
        for (AbstractInsnNode instruction = instructions.getFirst(); instruction != null; instruction = instruction.getNext()) copy.add(instruction.clone(labels));
        return copy;
    }

    private static InsnList begin(String event, int count) {
        InsnList code = new InsnList(); code.add(new LdcInsnNode(event)); push(code, count);
        code.add(new TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object")); return code;
    }
    private static void push(InsnList code, int value) {
        if (value <= 5) code.add(new InsnNode(Opcodes.ICONST_0 + value));
        else code.add(new IntInsnNode(Opcodes.BIPUSH, value));
    }
    private static void argument(InsnList code, int index, int local, int opcode, String box, String descriptor) {
        code.add(new InsnNode(Opcodes.DUP)); push(code, index); code.add(new VarInsnNode(opcode, local));
        if (box != null) code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, box, "valueOf", descriptor, false));
        code.add(new InsnNode(Opcodes.AASTORE));
    }
    private static void finish(InsnList code, boolean cancel) {
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, RELAY, cancel ? "cancel" : "fire",
            "(Ljava/lang/String;[Ljava/lang/Object;)" + (cancel ? "Z" : "V"), false));
    }
    private static InsnList fire(String event) { InsnList code = begin(event, 0); finish(code, false); return code; }
    private static InsnList camera(String event) {
        InsnList code = begin(event, 2);
        argument(code, 0, 0, Opcodes.ALOAD, null, null);
        argument(code, 1, 1, Opcodes.FLOAD, "java/lang/Float", "(F)Ljava/lang/Float;");
        finish(code, false); return code;
    }
    private static InsnList playerArguments(String event) {
        InsnList code = begin(event, 6);
        argument(code, 0, 0, Opcodes.ALOAD, null, null); argument(code, 1, 1, Opcodes.ALOAD, null, null);
        for (int index = 2; index <= 4; index++) argument(code, index, index * 2 - 2, Opcodes.DLOAD, "java/lang/Double", "(D)Ljava/lang/Double;");
        argument(code, 5, 9, Opcodes.FLOAD, "java/lang/Float", "(F)Ljava/lang/Float;");
        return code;
    }
    private static InsnList player(String event) { InsnList code = playerArguments(event); finish(code, false); return code; }
    private static InsnList cancellablePlayer() { InsnList code = playerArguments("gameplayPlayerPre"); finish(code, true); return cancel(code); }
    private static InsnList cancellable(String event, int receiver, int partial, int pass) {
        InsnList code = begin(event, 3);
        argument(code, 0, receiver, Opcodes.ALOAD, null, null);
        argument(code, 1, partial, Opcodes.FLOAD, "java/lang/Float", "(F)Ljava/lang/Float;");
        argument(code, 2, pass, Opcodes.ILOAD, "java/lang/Integer", "(I)Ljava/lang/Integer;");
        finish(code, true); return cancel(code);
    }
    private static InsnList cancel(InsnList code) {
        LabelNode resume = new LabelNode(); code.add(new JumpInsnNode(Opcodes.IFEQ, resume));
        code.add(new InsnNode(Opcodes.RETURN)); code.add(resume); return code;
    }
}
