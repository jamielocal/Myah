package dev.myah.compat.lunar;

import dev.myah.debug.MyahLog;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BiFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiOverlayDebug;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S02PacketChat;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.lwjgl.input.Mouse;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Adapts the vanilla hooks needed by Myah without installing a Forge loader into Lunar. */
public final class LunarEventBridge implements ClassFileTransformer {
    private static final String RELAY = "dev/myah/attach/LunarHookRelay";
    private static final String OBJECT_ARRAY = "[Ljava/lang/Object;";
    private static final Set<String> REQUIRED = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
        "tick", "overlay", "menu", "chat", "command", "guiInit", "mouseInput", "keyInput", "guiAction", "interactBlock", "debugText")));
    private static volatile boolean installed;
    private static volatile boolean enabled;
    private static NetworkManager lastNetwork;
    private static LunarEventBridge activeTransformer;
    private static java.lang.reflect.Method relayConnect;
    private static long tickCount;
    private static long frameCount;
    private final ClassLoader minecraftLoader;
    private final Set<String> applied = Collections.synchronizedSet(new HashSet<String>());

    private LunarEventBridge(ClassLoader minecraftLoader) { this.minecraftLoader = minecraftLoader; }

    public static boolean isInstalled() { return installed; }

    public static synchronized void install(Instrumentation instrumentation) throws Exception {
        if (installed) return;
        Class<?>[] targets = targets();
        if (!instrumentation.isRetransformClassesSupported()) throw new IllegalStateException("Lunar event hooks require class retransformation");
        for (Class<?> target : targets) if (!instrumentation.isModifiableClass(target)) {
            throw new IllegalStateException("A required Lunar event hook class cannot be transformed");
        }
        final java.lang.reflect.Method connect = Class.forName("dev.myah.attach.LunarHookRelay", true,
            Minecraft.class.getClassLoader()).getMethod("connect", BiFunction.class);
        relayConnect = connect;
        LunarEventBridge transformer = new LunarEventBridge(Minecraft.class.getClassLoader());
        activeTransformer = transformer;
        lastNetwork = null;
        connect.invoke(null, new BiFunction<String, Object[], Object>() {
            @Override public Object apply(String event, Object[] arguments) { return dispatch(event, arguments); }
        });
        instrumentation.addTransformer(transformer, true);
        try {
            instrumentation.retransformClasses(targets);
            if (!transformer.applied.containsAll(REQUIRED)) {
                Set<String> missing = new HashSet<String>(REQUIRED);
                missing.removeAll(transformer.applied);
                throw new IllegalStateException("Required Lunar event hooks were not found: " + missing);
            }
            enabled = true;
            installed = true;
            tickCount = 0;
            frameCount = 0;
            System.clearProperty("myah.lunar.eventFailure");
            System.setProperty("myah.lunar.events", "ready");
            System.setProperty("myah.lunar.ticks", "0");
            System.setProperty("myah.lunar.frames", "0");
            System.setProperty("myah.lunar.mouse", transformer.applied.contains("mouseEvent") ? "ready" : "unavailable");
            System.setProperty("myah.lunar.names", transformer.applied.contains("nameFormat") ? "ready" : "unavailable");
            if (Minecraft.getMinecraft().currentScreen != null) {
                dispatch("guiInit", new Object[] {Minecraft.getMinecraft().currentScreen});
                if (!enabled) throw new IllegalStateException("The initial Lunar GUI event failed");
            }
            MyahLog.info("Lunar event bridge installed (tick, HUD, menus, chat, commands, network state, GUI input)");
        } catch (Exception | LinkageError failure) {
            enabled = false;
            installed = false;
            System.setProperty("myah.lunar.events", "stopped");
            connect.invoke(null, new Object[] {null});
            instrumentation.removeTransformer(transformer);
            activeTransformer = null;
            try { instrumentation.retransformClasses(targets); }
            catch (Exception | LinkageError ignored) { MyahLog.info("Lunar event bridge rollback left disconnected relay calls"); }
            throw failure;
        }
    }

    public static synchronized void uninstall(Instrumentation instrumentation) throws Exception {
        enabled = false;
        installed = false;
        System.setProperty("myah.lunar.events", "stopped");
        if (relayConnect != null) relayConnect.invoke(null, new Object[] {null});
        LunarEventBridge transformer = activeTransformer;
        activeTransformer = null;
        if (transformer != null) {
            instrumentation.removeTransformer(transformer);
            instrumentation.retransformClasses(targets());
        }
    }

    private static Class<?>[] targets() {
        return new Class<?>[] {Minecraft.class, GuiIngame.class, EntityRenderer.class,
            NetHandlerPlayClient.class, EntityPlayerSP.class, GuiScreen.class, GuiMainMenu.class, PlayerControllerMP.class, GuiOverlayDebug.class,
            net.minecraft.entity.player.EntityPlayer.class};
    }

    private static NetworkManager network() {
        NetHandlerPlayClient handler = Minecraft.getMinecraft().getNetHandler();
        return handler == null ? null : handler.getNetworkManager();
    }

    private static Object dispatch(String event, Object[] arguments) {
        if (event.startsWith("gameplay")) return LunarGameplayBridge.dispatch(event, arguments);
        if (!enabled) {
            if ("guiAction".equals(event)) {
                try { invokeAction((GuiScreen) arguments[0], (net.minecraft.client.gui.GuiButton) arguments[1]); }
                catch (Exception failure) { MyahLog.info("Lunar GUI action unavailable after " + failure.getClass().getSimpleName()); }
            }
            return "chat".equals(event) ? arguments[0] : null;
        }
        try {
            if ("viewModel".equals(event)) {
                dev.myah.core.ViewModelHook.apply();
            } else if ("openGui".equals(event)) {
                Minecraft.getMinecraft().addScheduledTask(() -> dev.myah.ui.screen.ClickGuiScreens.open());
            } else if ("tickStart".equals(event)) {
                NetworkManager current = network();
                if (current != lastNetwork) {
                    NetworkManager previous = lastNetwork;
                    lastNetwork = current;
                    if (previous != null) FMLCommonHandler.instance().bus().post(new FMLNetworkEvent.ClientDisconnectionFromServerEvent(previous));
                    if (current != null) FMLCommonHandler.instance().bus().post(new FMLNetworkEvent.ClientConnectedToServerEvent(current, "LUNAR"));
                }
                FMLCommonHandler.instance().bus().post(new TickEvent.ClientTickEvent(TickEvent.Phase.START));
            } else if ("tickEnd".equals(event)) {
                FMLCommonHandler.instance().bus().post(new TickEvent.ClientTickEvent(TickEvent.Phase.END));
                if (++tickCount % 20 == 0) System.setProperty("myah.lunar.ticks", Long.toString(tickCount));
            } else if ("overlayPre".equals(event) || "overlayPost".equals(event)) {
                // Lunar fires this every frame, so avoid allocating a ScaledResolution per frame.
                RenderGameOverlayEvent parent = overlayParent((Float) arguments[0]);
                MinecraftForge.EVENT_BUS.post("overlayPre".equals(event)
                    ? new RenderGameOverlayEvent.Pre(parent, RenderGameOverlayEvent.ElementType.ALL)
                    : new RenderGameOverlayEvent.Post(parent, RenderGameOverlayEvent.ElementType.ALL));
                if ("overlayPost".equals(event)) frame();
            } else if ("menuPost".equals(event)) {
                Minecraft minecraft = Minecraft.getMinecraft();
                if (minecraft.currentScreen != null) {
                    System.setProperty("myah.lunar.screen", minecraft.currentScreen.getClass().getName());
                    ScaledResolution screen = scaledResolution(minecraft);
                    int x = Mouse.getX() * screen.getScaledWidth() / minecraft.displayWidth;
                    int y = screen.getScaledHeight() - Mouse.getY() * screen.getScaledHeight() / minecraft.displayHeight - 1;
                    MinecraftForge.EVENT_BUS.post(new GuiScreenEvent.DrawScreenEvent.Post(minecraft.currentScreen, x, y, (Float) arguments[0]));
                    frame();
                }
            } else if ("chat".equals(event)) {
                S02PacketChat packet = (S02PacketChat) arguments[0];
                // PacketThreadUtil normally ensures this, but retain vanilla behavior for unfamiliar packet wrappers.
                if (!Minecraft.getMinecraft().isCallingFromMinecraftThread()) return packet;
                ClientChatReceivedEvent chat = new ClientChatReceivedEvent(packet.getType(), packet.getChatComponent());
                return MinecraftForge.EVENT_BUS.post(chat) || chat.message == null ? null : new S02PacketChat(chat.message, packet.getType());
            } else if ("command".equals(event)) {
                return ClientCommandHandler.instance.executeCommand((EntityPlayerSP) arguments[0], (String) arguments[1]) != 0;
            } else if ("guiInit".equals(event)) {
                GuiScreen gui = (GuiScreen) arguments[0];
                java.util.List<net.minecraft.client.gui.GuiButton> buttons = ReflectionHelper.getPrivateValue(GuiScreen.class, gui, "buttonList", "field_146292_n");
                MinecraftForge.EVENT_BUS.post(new GuiScreenEvent.InitGuiEvent.Post(gui, buttons));
            } else if ("mouseInput".equals(event)) {
                return MinecraftForge.EVENT_BUS.post(new GuiScreenEvent.MouseInputEvent.Pre((GuiScreen) arguments[0]));
            } else if ("keyInput".equals(event)) {
                return MinecraftForge.EVENT_BUS.post(new GuiScreenEvent.KeyboardInputEvent.Pre((GuiScreen) arguments[0]));
            } else if ("mouseEvent".equals(event)) {
                return MinecraftForge.EVENT_BUS.post(new net.minecraftforge.client.event.MouseEvent());
            } else if ("debugText".equals(event)) {
                @SuppressWarnings("unchecked") java.util.List<String> lines = (java.util.List<String>) arguments[0];
                RenderGameOverlayEvent parent = new RenderGameOverlayEvent(0F, new ScaledResolution(Minecraft.getMinecraft()));
                RenderGameOverlayEvent.Text text = new RenderGameOverlayEvent.Text(parent,
                    new java.util.ArrayList<String>(lines), new java.util.ArrayList<String>());
                MinecraftForge.EVENT_BUS.post(text);
                lines.clear(); lines.addAll(text.left);
            } else if ("interactBlock".equals(event)) {
                return MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.PlayerInteractEvent(
                    (net.minecraft.entity.player.EntityPlayer) arguments[0],
                    net.minecraftforge.event.entity.player.PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK,
                    (net.minecraft.util.BlockPos) arguments[2], (net.minecraft.util.EnumFacing) arguments[3],
                    (net.minecraft.world.World) arguments[1]));
            } else if ("nameFormat".equals(event)) {
                net.minecraft.entity.player.EntityPlayer player = (net.minecraft.entity.player.EntityPlayer) arguments[0];
                net.minecraft.util.IChatComponent original = (net.minecraft.util.IChatComponent) arguments[1];
                if (original == null) return null;
                net.minecraftforge.event.entity.player.PlayerEvent.NameFormat name =
                    new net.minecraftforge.event.entity.player.PlayerEvent.NameFormat(player, player.getName());
                name.displayname = original.getFormattedText();
                MinecraftForge.EVENT_BUS.post(name);
                if (name.displayname != null && !name.displayname.equals(original.getFormattedText())) {
                    arguments[1] = new net.minecraft.util.ChatComponentText(name.displayname).setChatStyle(original.getChatStyle().createShallowCopy());
                }
            } else if ("guiActionPre".equals(event)) {
                GuiScreen gui = (GuiScreen) arguments[0];
                net.minecraft.client.gui.GuiButton button = (net.minecraft.client.gui.GuiButton) arguments[1];
                java.util.List<net.minecraft.client.gui.GuiButton> buttons = ReflectionHelper.getPrivateValue(GuiScreen.class, gui, "buttonList", "field_146292_n");
                return MinecraftForge.EVENT_BUS.post(new GuiScreenEvent.ActionPerformedEvent.Pre(gui, button, buttons));
            }
        } catch (Throwable failure) {
            enabled = false;
            System.setProperty("myah.lunar.events", "disabled");
            System.setProperty("myah.lunar.eventFailure", failure.getClass().getSimpleName() + ":" + event);
            MyahLog.info("Lunar event bridge disabled after " + failure.getClass().getSimpleName() + " in " + event);
        }
        return "chat".equals(event) ? arguments[0] : null;
    }

    // Cached per-frame wrappers: lunar calls these hooks once per rendered frame, so reusing
    // them keeps the hot path allocation-free when the resolution has not changed.
    private static ScaledResolution cachedScaled;
    private static RenderGameOverlayEvent cachedOverlayParent;
    private static float cachedOverlayPartial;

    private static ScaledResolution scaledResolution(Minecraft minecraft) {
        if (cachedScaled == null
            || cachedScaled.getScaledWidth() != minecraft.displayWidth / Math.max(1, minecraft.gameSettings.guiScale)
            || cachedScaled.getScaledHeight() != minecraft.displayHeight / Math.max(1, minecraft.gameSettings.guiScale)) {
            cachedScaled = new ScaledResolution(minecraft);
        }
        return cachedScaled;
    }

    private static RenderGameOverlayEvent overlayParent(float partialTicks) {
        if (cachedOverlayParent == null || cachedScaled == null) {
            cachedOverlayParent = new RenderGameOverlayEvent(partialTicks, scaledResolution(Minecraft.getMinecraft()));
            cachedOverlayPartial = partialTicks;
        } else if (cachedOverlayPartial != partialTicks) {
            cachedOverlayParent = new RenderGameOverlayEvent(partialTicks, cachedScaled);
            cachedOverlayPartial = partialTicks;
        }
        return cachedOverlayParent;
    }

    private static void frame() {
        if (++frameCount % 60 == 0) System.setProperty("myah.lunar.frames", Long.toString(frameCount));
    }

    private static void invokeAction(GuiScreen gui, net.minecraft.client.gui.GuiButton button) throws Exception {
        ReflectionHelper.findMethod(GuiScreen.class, gui, new String[] {"actionPerformed", "func_146284_a"},
            net.minecraft.client.gui.GuiButton.class).invoke(gui, button);
    }

    @Override public byte[] transform(ClassLoader loader, String name, Class<?> type, ProtectionDomain domain, byte[] bytes) {
        if (loader != minecraftLoader) return null;
        return patch(name, bytes, applied);
    }

    static byte[] patch(String className, byte[] bytes, Set<String> applied) {
        if (!Arrays.asList("net/minecraft/client/Minecraft", "net/minecraft/client/gui/GuiIngame",
            "net/minecraft/client/renderer/EntityRenderer", "net/minecraft/client/network/NetHandlerPlayClient",
            "net/minecraft/client/entity/EntityPlayerSP", "net/minecraft/client/gui/GuiScreen",
            "net/minecraft/client/gui/GuiMainMenu", "net/minecraft/client/multiplayer/PlayerControllerMP",
            "net/minecraft/client/gui/GuiOverlayDebug", "net/minecraft/entity/player/EntityPlayer").contains(className)) return null;
        ClassNode node = new ClassNode(Opcodes.ASM5);
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        Set<String> changedHooks = new HashSet<String>();
        for (Object item : node.methods) {
            MethodNode method = (MethodNode) item;
            String hook = hook(className, method.name, method.desc);
            if (hook == null) continue;
            if (hasRelay(method)) { applied.add(hook); continue; }
            if ("tick".equals(hook)) {
                if (mouseLoop(method)) changedHooks.add("mouseEvent");
                method.instructions.insert(fire("tickStart"));
                beforeReturns(method, fire("tickEnd"));
            } else if ("overlay".equals(hook)) {
                method.instructions.insert(fireFloat("overlayPre", 1));
                beforeReturns(method, fireFloat("overlayPost", 1));
            } else if ("menu".equals(hook)) {
                beforeReturns(method, fireFloat("menuPost", 1));
            } else if ("chat".equals(hook)) {
                AbstractInsnNode enqueue = threadEnqueue(method);
                if (enqueue == null) continue;
                method.instructions.insert(enqueue, rewriteChat());
            } else if ("command".equals(hook)) {
                method.instructions.insert(cancelCommand());
            } else if ("guiInit".equals(hook)) {
                beforeReturns(method, fireThis("guiInit"));
            } else if ("guiAction".equals(hook)) {
                method.instructions.insert(cancelGuiAction());
            } else if ("interactBlock".equals(hook)) {
                InsnList code = begin("interactBlock", 4);
                argument(code, 0, 1); argument(code, 1, 2); argument(code, 2, 4); argument(code, 3, 5);
                code.add(call("cancel", "(Ljava/lang/String;" + OBJECT_ARRAY + ")Z"));
                LabelNode resume = new LabelNode();
                code.add(new JumpInsnNode(Opcodes.IFEQ, resume));
                code.add(new InsnNode(Opcodes.ICONST_0)); code.add(new InsnNode(Opcodes.IRETURN));
                code.add(resume); code.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                method.instructions.insert(code);
            } else if ("debugText".equals(hook)) {
                int local = method.maxLocals++;
                for (AbstractInsnNode instruction = method.instructions.getFirst(); instruction != null;) {
                    AbstractInsnNode next = instruction.getNext();
                    if (instruction.getOpcode() == Opcodes.ARETURN) {
                        InsnList code = new InsnList();
                        code.add(new VarInsnNode(Opcodes.ASTORE, local));
                        InsnList event = begin("debugText", 1); argument(event, 0, local);
                        event.add(call("fire", "(Ljava/lang/String;" + OBJECT_ARRAY + ")V"));
                        code.add(event); code.add(new VarInsnNode(Opcodes.ALOAD, local));
                        method.instructions.insertBefore(instruction, code);
                    }
                    instruction = next;
                }
            } else if ("nameFormat".equals(hook)) {
                int component = method.maxLocals++, arguments = method.maxLocals++;
                for (AbstractInsnNode instruction = method.instructions.getFirst(); instruction != null;) {
                    AbstractInsnNode next = instruction.getNext();
                    if (instruction.getOpcode() == Opcodes.ARETURN) {
                        InsnList code = new InsnList(); code.add(new VarInsnNode(Opcodes.ASTORE, component));
                        InsnList event = begin("nameFormat", 2); argument(event, 0, 0); argument(event, 1, component);
                        event.add(new InsnNode(Opcodes.DUP)); event.add(new VarInsnNode(Opcodes.ASTORE, arguments));
                        event.add(call("fire", "(Ljava/lang/String;" + OBJECT_ARRAY + ")V"));
                        code.add(event); code.add(new VarInsnNode(Opcodes.ALOAD, arguments)); code.add(new InsnNode(Opcodes.ICONST_1));
                        code.add(new InsnNode(Opcodes.AALOAD)); code.add(new TypeInsnNode(Opcodes.CHECKCAST, "net/minecraft/util/IChatComponent"));
                        method.instructions.insertBefore(instruction, code);
                    }
                    instruction = next;
                }
            } else {
                method.instructions.insert(cancelThis(hook));
            }
            changedHooks.add(hook);
            changed = true;
        }
        if (!changed) return null;
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        applied.addAll(changedHooks);
        return writer.toByteArray();
    }

    private static String hook(String owner, String name, String descriptor) {
        if ("net/minecraft/client/Minecraft".equals(owner) && "runTick".equals(name) && "()V".equals(descriptor)) return "tick";
        if ("net/minecraft/client/gui/GuiIngame".equals(owner) && "renderGameOverlay".equals(name) && "(F)V".equals(descriptor)) return "overlay";
        if ("net/minecraft/client/renderer/EntityRenderer".equals(owner) && "updateCameraAndRender".equals(name) && "(FJ)V".equals(descriptor)) return "menu";
        if ("net/minecraft/client/network/NetHandlerPlayClient".equals(owner) && "handleChat".equals(name)
            && "(Lnet/minecraft/network/play/server/S02PacketChat;)V".equals(descriptor)) return "chat";
        if ("net/minecraft/client/entity/EntityPlayerSP".equals(owner) && "sendChatMessage".equals(name) && "(Ljava/lang/String;)V".equals(descriptor)) return "command";
        if ("net/minecraft/client/multiplayer/PlayerControllerMP".equals(owner) && "onPlayerRightClick".equals(name)
            && "(Lnet/minecraft/client/entity/EntityPlayerSP;Lnet/minecraft/client/multiplayer/WorldClient;Lnet/minecraft/item/ItemStack;Lnet/minecraft/util/BlockPos;Lnet/minecraft/util/EnumFacing;Lnet/minecraft/util/Vec3;)Z".equals(descriptor)) return "interactBlock";
        if ("net/minecraft/client/gui/GuiOverlayDebug".equals(owner) && ("getDebugInfoLeft".equals(name) || "call".equals(name))
            && "()Ljava/util/List;".equals(descriptor)) return "debugText";
        if ("net/minecraft/entity/player/EntityPlayer".equals(owner) && "getDisplayName".equals(name)
            && "()Lnet/minecraft/util/IChatComponent;".equals(descriptor)) return "nameFormat";
        if ("net/minecraft/client/gui/GuiMainMenu".equals(owner) && "actionPerformed".equals(name)
            && "(Lnet/minecraft/client/gui/GuiButton;)V".equals(descriptor)) return "guiAction";
        if ("net/minecraft/client/gui/GuiScreen".equals(owner)) {
            if ("setWorldAndResolution".equals(name) && "(Lnet/minecraft/client/Minecraft;II)V".equals(descriptor)) return "guiInit";
            if ("handleMouseInput".equals(name) && "()V".equals(descriptor)) return "mouseInput";
            if ("handleKeyboardInput".equals(name) && "()V".equals(descriptor)) return "keyInput";
        }
        return null;
    }

    private static boolean mouseLoop(MethodNode method) {
        for (AbstractInsnNode instruction = method.instructions.getFirst(); instruction != null; instruction = instruction.getNext()) {
            if (!(instruction instanceof MethodInsnNode)) continue;
            MethodInsnNode next = (MethodInsnNode) instruction;
            if (!"org/lwjgl/input/Mouse".equals(next.owner) || !"next".equals(next.name) || !"()Z".equals(next.desc)) continue;
            AbstractInsnNode test = instruction.getNext();
            while (test != null && test.getOpcode() < 0) test = test.getNext();
            if (!(test instanceof JumpInsnNode) || test.getOpcode() != Opcodes.IFEQ) continue;
            AbstractInsnNode header = instruction.getPrevious();
            while (header != null && !(header instanceof LabelNode)) header = header.getPrevious();
            if (header == null) continue;
            InsnList event = begin("mouseEvent", 0);
            event.add(call("cancel", "(Ljava/lang/String;" + OBJECT_ARRAY + ")Z"));
            event.add(new JumpInsnNode(Opcodes.IFNE, (LabelNode) header));
            method.instructions.insert(test, event);
            return true;
        }
        return false;
    }

    private static boolean hasRelay(MethodNode method) {
        for (AbstractInsnNode instruction = method.instructions.getFirst(); instruction != null; instruction = instruction.getNext()) {
            if (instruction instanceof MethodInsnNode && RELAY.equals(((MethodInsnNode) instruction).owner)) return true;
        }
        return false;
    }

    private static AbstractInsnNode threadEnqueue(MethodNode method) {
        for (AbstractInsnNode instruction = method.instructions.getFirst(); instruction != null; instruction = instruction.getNext()) {
            if (instruction instanceof MethodInsnNode) {
                MethodInsnNode call = (MethodInsnNode) instruction;
                if ("net/minecraft/network/PacketThreadUtil".equals(call.owner) && "checkThreadAndEnqueue".equals(call.name)) return instruction;
            }
        }
        return null;
    }

    private static InsnList fire(String event) {
        InsnList code = begin(event, 0);
        code.add(call("fire", "(Ljava/lang/String;" + OBJECT_ARRAY + ")V"));
        return code;
    }

    private static InsnList fireFloat(String event, int local) {
        InsnList code = begin(event, 1);
        code.add(new InsnNode(Opcodes.DUP));
        code.add(new InsnNode(Opcodes.ICONST_0));
        code.add(new VarInsnNode(Opcodes.FLOAD, local));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Float", "valueOf", "(F)Ljava/lang/Float;", false));
        code.add(new InsnNode(Opcodes.AASTORE));
        code.add(call("fire", "(Ljava/lang/String;" + OBJECT_ARRAY + ")V"));
        return code;
    }

    private static InsnList fireThis(String event) {
        InsnList code = begin(event, 1);
        argument(code, 0, 0);
        code.add(call("fire", "(Ljava/lang/String;" + OBJECT_ARRAY + ")V"));
        return code;
    }

    private static InsnList cancelThis(String event) {
        InsnList code = begin(event, 1);
        argument(code, 0, 0);
        code.add(call("cancel", "(Ljava/lang/String;" + OBJECT_ARRAY + ")Z"));
        return returnIfTrue(code);
    }

    private static InsnList cancelCommand() {
        InsnList code = begin("command", 2);
        argument(code, 0, 0);
        argument(code, 1, 1);
        code.add(call("cancel", "(Ljava/lang/String;" + OBJECT_ARRAY + ")Z"));
        return returnIfTrue(code);
    }

    private static InsnList cancelGuiAction() {
        InsnList code = begin("guiActionPre", 2);
        argument(code, 0, 0);
        argument(code, 1, 1);
        code.add(call("cancel", "(Ljava/lang/String;" + OBJECT_ARRAY + ")Z"));
        return returnIfTrue(code);
    }

    private static InsnList rewriteChat() {
        InsnList code = begin("chat", 1);
        argument(code, 0, 1);
        code.add(call("rewrite", "(Ljava/lang/String;" + OBJECT_ARRAY + ")Ljava/lang/Object;"));
        code.add(new TypeInsnNode(Opcodes.CHECKCAST, "net/minecraft/network/play/server/S02PacketChat"));
        code.add(new VarInsnNode(Opcodes.ASTORE, 1));
        code.add(new VarInsnNode(Opcodes.ALOAD, 1));
        LabelNode resume = new LabelNode();
        code.add(new JumpInsnNode(Opcodes.IFNONNULL, resume));
        code.add(new InsnNode(Opcodes.RETURN));
        code.add(resume);
        code.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        return code;
    }

    private static InsnList returnIfTrue(InsnList code) {
        LabelNode resume = new LabelNode();
        code.add(new JumpInsnNode(Opcodes.IFEQ, resume));
        code.add(new InsnNode(Opcodes.RETURN));
        code.add(resume);
        code.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        return code;
    }

    private static InsnList begin(String event, int arguments) {
        InsnList code = new InsnList();
        code.add(new LdcInsnNode(event));
        code.add(new InsnNode(Opcodes.ICONST_0 + arguments));
        code.add(new TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object"));
        return code;
    }

    private static void argument(InsnList code, int index, int local) {
        code.add(new InsnNode(Opcodes.DUP));
        code.add(new InsnNode(Opcodes.ICONST_0 + index));
        code.add(new VarInsnNode(Opcodes.ALOAD, local));
        code.add(new InsnNode(Opcodes.AASTORE));
    }

    private static MethodInsnNode call(String method, String descriptor) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, RELAY, method, descriptor, false);
    }

    private static void beforeReturns(MethodNode method, InsnList template) {
        for (AbstractInsnNode instruction = method.instructions.getFirst(); instruction != null;) {
            AbstractInsnNode next = instruction.getNext();
            if (instruction.getOpcode() == Opcodes.RETURN) {
                InsnList copy = new InsnList();
                java.util.Map<LabelNode, LabelNode> labels = new java.util.HashMap<LabelNode, LabelNode>();
                for (AbstractInsnNode item = template.getFirst(); item != null; item = item.getNext()) copy.add(item.clone(labels));
                method.instructions.insertBefore(instruction, copy);
            }
            instruction = next;
        }
    }
}
