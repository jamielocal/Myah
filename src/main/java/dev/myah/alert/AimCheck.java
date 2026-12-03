package dev.myah.alert;

import dev.myah.config.MyahConfig;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S0BPacketAnimation;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S18PacketEntityTeleport;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;

/** Passive combat-only analysis of rotation packets; every packet continues to vanilla unchanged. */
public final class AimCheck {
    private final MyahConfig config;
    private final MovementAnomalyService alerts;
    private final Map<Integer, Observed> players = new HashMap<Integer, Observed>();
    private World world;
    private volatile long generation;
    private long lastTick;
    private boolean lastSnaps, lastMovement;

    public AimCheck(MyahConfig config, MovementAnomalyService alerts) { this.config = config; this.alerts = alerts; }

    public void tick(Minecraft minecraft) {
        long now = now();
        if (world != minecraft.theWorld || lastTick != 0L && now - lastTick > 250L || !config.detection.anticheat
            || lastSnaps != config.detection.snapRotations || lastMovement != config.detection.aimMovement) clear();
        world = minecraft.theWorld;
        lastTick = now;
        lastSnaps = config.detection.snapRotations;
        lastMovement = config.detection.aimMovement;
        Iterator<Map.Entry<Integer, Observed>> iterator = players.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, Observed> entry = iterator.next();
            if (world == null || world.getEntityByID(entry.getKey()) == null || now - entry.getValue().lastSeen > 5000L) iterator.remove();
        }
    }

    public void onPacket(Object packet) {
        if (!(packet instanceof S14PacketEntity
            || packet instanceof S0BPacketAnimation || packet instanceof S18PacketEntityTeleport
            || packet instanceof S08PacketPlayerPosLook)) return;
        final long received = now(), expected = generation;
        Minecraft.getMinecraft().addScheduledTask(() -> {
            Minecraft minecraft = Minecraft.getMinecraft();
            if (expected != generation || world == null || world != minecraft.theWorld || !config.detection.anticheat
                || !config.detection.snapRotations && !config.detection.aimMovement) return;
            if (now() - received > 200L || lastTick == 0L || now() - lastTick > 250L) { clear(); return; }
            if (packet instanceof S08PacketPlayerPosLook) { clear(); return; }
            if (packet instanceof S18PacketEntityTeleport) {
                // Even routine absolute syncs interrupt the raw rotation sequence. Never compare across them.
                players.remove(((S18PacketEntityTeleport) packet).getEntityId());
                return;
            }
            if (packet instanceof S0BPacketAnimation) {
                S0BPacketAnimation animation = (S0BPacketAnimation) packet;
                Entity entity = world.getEntityByID(animation.getEntityID());
                if (animation.getAnimationType() == 0 && entity instanceof EntityPlayer && eligible((EntityPlayer) entity, minecraft)) {
                    Observed observed = observed((EntityPlayer) entity, received);
                    observed.lastSwing = received;
                }
                return;
            }
            S14PacketEntity look = (S14PacketEntity) packet;
            Entity entity = look.getEntity(world);
            if (!(entity instanceof EntityPlayer)) return;
            EntityPlayer player = (EntityPlayer) entity;
            if (!eligible(player, minecraft)) { players.remove(player.getEntityId()); return; }
            Observed observed = observed(player, received);
            // Relative movement without a look update confirms the last coarse server heading.
            // Never use the zero-filled yaw/pitch fields of a movement-only packet as rotations.
            if (!observed.rotation.update(look)) return;
            float yaw = observed.rotation.yaw, pitch = observed.rotation.pitch;
            boolean combat = observed.lastSwing != Long.MIN_VALUE && received - observed.lastSwing >= 0L
                && received - observed.lastSwing <= 700L;
            int target = combat ? alignedTarget(player, yaw, pitch) : -1;
            for (AimRotationTiming.Check check : observed.timing.observe(yaw, pitch, received, combat, target)) {
                if (check == AimRotationTiming.Check.SNAP_ROTATIONS && config.detection.snapRotations
                    || check == AimRotationTiming.Check.AIM_MOVEMENT && config.detection.aimMovement) alerts.reportAim(player, check);
            }
        });
    }

    private Observed observed(EntityPlayer player, long now) {
        Observed value = players.get(player.getEntityId());
        if (value == null || !value.uuid.equals(player.getUniqueID())) {
            value = new Observed(player.getUniqueID());
            players.put(player.getEntityId(), value);
        }
        value.lastSeen = now;
        return value;
    }

    private static boolean eligible(EntityPlayer player, Minecraft minecraft) {
        if (player == minecraft.thePlayer || !player.isEntityAlive() || player.isSpectator() || player.isRiding()
            || player.isPlayerSleeping() || minecraft.thePlayer == null || minecraft.getNetHandler() == null
            || player.getDistanceSqToEntity(minecraft.thePlayer) > 48D * 48D) return false;
        NetworkPlayerInfo info = minecraft.getNetHandler().getPlayerInfo(player.getUniqueID());
        return info != null && (info.getGameType() == WorldSettings.GameType.SURVIVAL
            || info.getGameType() == WorldSettings.GameType.ADVENTURE);
    }

    private int alignedTarget(EntityPlayer player, float yaw, float pitch) {
        if (!Float.isFinite(yaw) || !Float.isFinite(pitch) || Math.abs(pitch) > 90F) return -1;
        double yawRadians = Math.toRadians(yaw), pitchRadians = Math.toRadians(pitch);
        Vec3 eye = new Vec3(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        Vec3 end = eye.addVector(-Math.sin(yawRadians) * Math.cos(pitchRadians) * 4.75D,
            -Math.sin(pitchRadians) * 4.75D, Math.cos(yawRadians) * Math.cos(pitchRadians) * 4.75D);
        double nearest = Double.MAX_VALUE;
        int result = -1;
        for (EntityPlayer target : world.playerEntities) {
            double distance = player.getDistanceSqToEntity(target);
            if (target == player || !target.isEntityAlive() || target.isSpectator() || distance < .49D
                || distance > 4.75D * 4.75D || !player.canEntityBeSeen(target)) continue;
            net.minecraft.util.MovingObjectPosition hit = target.getEntityBoundingBox().expand(.2D, .2D, .2D).calculateIntercept(eye, end);
            if (hit != null && eye.squareDistanceTo(hit.hitVec) < nearest) {
                nearest = eye.squareDistanceTo(hit.hitVec);
                result = target.getEntityId();
            }
        }
        return result;
    }

    static float decode(byte angle) { return angle * (360F / 256F); }
    public void clear() { generation++; players.clear(); world = null; lastTick = 0L; }
    private static long now() { return TimeUnit.NANOSECONDS.toMillis(System.nanoTime()); }

    private static final class Observed {
        final UUID uuid;
        final AimRotationTiming timing = new AimRotationTiming();
        long lastSwing = Long.MIN_VALUE, lastSeen;
        final ReportedRotation rotation = new ReportedRotation();
        Observed(UUID uuid) { this.uuid = uuid; }
    }

    static final class ReportedRotation {
        float yaw, pitch;
        private boolean known;
        boolean update(S14PacketEntity packet) {
            if (packet.func_149060_h()) {
                yaw = decode(packet.func_149066_f());
                pitch = decode(packet.func_149063_g());
                known = true;
            }
            return known;
        }
    }
}
