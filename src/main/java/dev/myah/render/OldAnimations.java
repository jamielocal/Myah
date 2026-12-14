package dev.myah.render;

import dev.myah.config.MyahConfig;
import dev.myah.core.MyahCore;
import dev.myah.debug.MyahLog;
import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.util.Timer;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/**
 * 1.7-style first-person animations. Purely visual and client-side: no packets are sent.
 *
 * <p>1.8 renders blocking, eating, drinking and bow use with zero swing, and ignores attack clicks while
 * an item is in use. 1.7 showed the swing in all of those poses. The first-person hook asks
 * {@link #usingSwing(float)} for the swing value, and the tick handler restarts the local swing while
 * attack is held during use, which is what makes block-hitting animate.
 */
public final class OldAnimations {
    private static Field timer;
    private static boolean timerUnavailable;

    public static boolean enabled() {
        if (!MyahCore.isAvailable()) return false;
        MyahConfig.Utilities settings = MyahCore.get().config().get().utilities;
        return settings.animations && MyahConfig.ANIMATION_STYLE_1_7.equals(settings.animationStyle);
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !enabled()) return;
        Minecraft minecraft = Minecraft.getMinecraft();
        EntityPlayerSP player = minecraft.thePlayer;
        if (player == null || minecraft.currentScreen != null || !player.isUsingItem()
            || !minecraft.gameSettings.keyBindAttack.isKeyDown()) return;
        if (restartSwing(player.isSwingInProgress, player.swingProgressInt)) {
            // Local animation state only; EntityPlayerSP.swingItem() would also send a swing packet.
            player.swingProgressInt = -1;
            player.isSwingInProgress = true;
        }
    }

    /** Mirrors vanilla's swing restart: idle, past the halfway point of a 6-tick swing, or not started. */
    static boolean restartSwing(boolean inProgress, int progress) {
        return !inProgress || progress >= 3 || progress < 0;
    }

    /**
     * Swing progress for the first-person pose of an item in use. Returns {@code vanilla} (1.8's 0) when
     * the module is off or anything is unavailable.
     */
    public static float usingSwing(float vanilla) {
        if (!enabled()) return vanilla;
        try {
            EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
            return player == null ? vanilla : player.getSwingProgress(partialTicks());
        } catch (RuntimeException unavailable) {
            return vanilla;
        }
    }

    private static float partialTicks() {
        if (timerUnavailable) return 1F;
        try {
            if (timer == null) timer = ReflectionHelper.findField(Minecraft.class, "timer", "field_71428_T");
            return ((Timer) timer.get(Minecraft.getMinecraft())).renderPartialTicks;
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            timerUnavailable = true;
            MyahLog.warn("Animations: render timer unavailable, using whole-tick swing", unavailable);
            return 1F;
        }
    }
}
