package dev.myah.performance;

import dev.myah.config.MyahConfig;
import dev.myah.debug.MyahLog;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.IBossDisplayData;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.opengl.Display;

/**
 * Lunar/Badlion-style client optimisations built only on Forge events, so they work on Forge and OneClient
 * without patching vanilla classes: an unfocused/minimised frame cap, entity and armor-stand render
 * distances, name-tag distance, and a particle cap. Each part fails closed (disables itself) if a client
 * does not support it.
 */
public final class PerformanceEvents {
    private final MyahConfig config;
    private long lastFrameNanos;
    private boolean frameCapUnavailable;
    private Field particleLists;
    private boolean particlesUnavailable;

    public PerformanceEvents(MyahConfig config) { this.config = config; }

    /** Second guard in case the client identity is only known after registration. */
    private boolean active() {
        return config.performance.enabled && !dev.myah.core.ClientIdentity.isOneClient();
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onRenderLiving(RenderLivingEvent.Pre event) {
        MyahConfig.Performance settings = config.performance;
        if (!active() || event.entity == null) return;
        Minecraft minecraft = Minecraft.getMinecraft();
        Entity viewer = minecraft.getRenderViewEntity();
        if (viewer == null || event.entity == viewer || isRideLinked(event.entity, minecraft.thePlayer)) return;
        boolean hiddenNameless = event.entity instanceof EntityArmorStand && event.entity.isInvisible()
            && !(event.entity.hasCustomName() && event.entity.getAlwaysRenderNameTag());
        if (PerformanceRules.skipModel(kind(event.entity), viewer.getDistanceSqToEntity(event.entity), settings.mobDistance,
            settings.armorStandDistance, settings.hideHiddenArmorStands, hiddenNameless)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onRenderNameTag(RenderLivingEvent.Specials.Pre event) {
        MyahConfig.Performance settings = config.performance;
        if (!active() || event.entity == null) return;
        Entity viewer = Minecraft.getMinecraft().getRenderViewEntity();
        if (viewer == null || event.entity == viewer) return;
        if (PerformanceRules.skipNameTag(viewer.getDistanceSqToEntity(event.entity), settings.nameTagDistance)) event.setCanceled(true);
    }

    /** Paces frames after they are drawn while the window is unfocused (configurable) or minimised (5 FPS). */
    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || frameCapUnavailable) return;
        MyahConfig.Performance settings = config.performance;
        try {
            int fps = active() && settings.limitUnfocused
                ? PerformanceRules.frameCap(Display.isVisible(), Display.isActive(), settings.unfocusedFps) : 0;
            long wait = PerformanceRules.frameWaitNanos(lastFrameNanos, System.nanoTime(), fps);
            if (wait > 0L) Thread.sleep(wait / 1_000_000L, (int) (wait % 1_000_000L));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Throwable unsupported) {
            frameCapUnavailable = true;
            MyahLog.warn("Unfocused FPS limit unavailable on this client", unsupported);
        }
        lastFrameNanos = System.nanoTime();
    }

    /** Drops the oldest particles once a layer exceeds the cap; runs after the particle update each tick. */
    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        MyahConfig.Performance settings = config.performance;
        if (event.phase != TickEvent.Phase.END || !active() || particlesUnavailable
            || settings.particleCap >= PerformanceRules.VANILLA_PARTICLE_CAP) return;
        EffectRenderer effects = Minecraft.getMinecraft().effectRenderer;
        if (effects == null) return;
        try {
            Object value = particleField().get(effects);
            if (!(value instanceof List[][])) return;
            for (List<?>[] layer : (List<?>[][]) value) {
                if (layer == null) continue;
                for (List<?> particles : layer) {
                    if (particles == null) continue;
                    int excess = PerformanceRules.particleExcess(particles.size(), settings.particleCap);
                    if (excess > 0) particles.subList(0, excess).clear();
                }
            }
        } catch (Throwable unsupported) {
            particlesUnavailable = true;
            MyahLog.warn("Particle cap unavailable on this client", unsupported);
        }
    }

    /** Found by type, so it works under Forge (SRG) and OneClient (intermediary) names alike. */
    private Field particleField() throws NoSuchFieldException {
        if (particleLists != null) return particleLists;
        for (Field field : EffectRenderer.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) && field.getType() == List[][].class) {
                field.setAccessible(true);
                return particleLists = field;
            }
        }
        throw new NoSuchFieldException("EffectRenderer particle layers");
    }

    private static PerformanceRules.Kind kind(EntityLivingBase entity) {
        if (entity instanceof EntityPlayer) return PerformanceRules.Kind.PLAYER;
        if (entity instanceof IBossDisplayData) return PerformanceRules.Kind.BOSS;
        if (entity instanceof EntityArmorStand) return PerformanceRules.Kind.ARMOR_STAND;
        return PerformanceRules.Kind.MOB;
    }

    private static boolean isRideLinked(Entity entity, Entity player) {
        return player != null && (player.ridingEntity == entity || entity.riddenByEntity == player);
    }
}
