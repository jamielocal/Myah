package dev.myah.core;

import dev.myah.chat.MyahChat;
import dev.myah.config.MyahConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MovingObjectPosition;

/** Reports when a local swing at a crosshair-targeted player receives no local hurt-time confirmation. */
public final class HitRegService {
    private static final long CONFIRMATION_WINDOW_MS = 350L;
    private static final long ALERT_COOLDOWN_MS = 1000L;
    private final MyahConfig config;
    private boolean swinging;
    private PendingHit pending;
    private long lastAlert;

    public HitRegService(MyahConfig config) {
        this.config = config;
    }

    public void tick() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (!config.utilities.hitReg || minecraft.thePlayer == null || minecraft.theWorld == null || minecraft.currentScreen != null) {
            reset();
            return;
        }
        long now = System.currentTimeMillis();
        if (pending != null) {
            if (pending.target.isDead || isConfirmed(pending.hurtTime, pending.target.hurtTime)) {
                pending = null;
            } else if (now >= pending.deadline) {
                if (now - lastAlert >= ALERT_COOLDOWN_MS) {
                    MyahChat.info("HitReg: no client hit confirmation on " + pending.target.getName());
                    lastAlert = now;
                }
                pending = null;
            }
        }
        boolean currentSwing = minecraft.thePlayer.isSwingInProgress;
        if (currentSwing && !swinging && pending == null) {
            MovingObjectPosition hit = minecraft.objectMouseOver;
            if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY
                && hit.entityHit instanceof EntityPlayer && hit.entityHit != minecraft.thePlayer) {
                EntityPlayer target = (EntityPlayer) hit.entityHit;
                pending = new PendingHit(target, target.hurtTime, now + CONFIRMATION_WINDOW_MS);
            }
        }
        swinging = currentSwing;
    }

    public void reset() {
        swinging = false;
        pending = null;
    }

    static boolean isConfirmed(int before, int after) {
        return after > before;
    }

    private static final class PendingHit {
        private final EntityPlayer target;
        private final int hurtTime;
        private final long deadline;

        private PendingHit(EntityPlayer target, int hurtTime, long deadline) {
            this.target = target;
            this.hurtTime = hurtTime;
            this.deadline = deadline;
        }
    }
}
