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
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S03PacketTimeUpdate;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S18PacketEntityTeleport;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;

/** Passive adaptations of Blink, IllegalAngles, and AutoArmor observations. */
public final class PlayerCheckService {
    private final MyahConfig config;
    private final MovementAnomalyService alerts;
    private final Map<Integer, Observed> players = new HashMap<Integer, Observed>();
    private World world;
    private volatile long generation;
    private long lastTick, serverTime = -1L;
    private int enabledChecks;

    public PlayerCheckService(MyahConfig config, MovementAnomalyService alerts) {
        this.config = config;
        this.alerts = alerts;
    }

    public void tick(Minecraft minecraft) {
        long now = now();
        int enabled = (config.detection.illegalAngles ? 2 : 0)
            | (config.detection.autoArmor ? 4 : 0);
        if (world != minecraft.theWorld || lastTick != 0L && now - lastTick > 250L
            || !config.detection.anticheat || enabled != enabledChecks) clear();
        world = minecraft.theWorld;
        lastTick = now;
        enabledChecks = enabled;
        if (world == null || !config.detection.anticheat) return;
        Iterator<Map.Entry<Integer, Observed>> iterator = players.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, Observed> entry = iterator.next();
            Entity entity = world.getEntityByID(entry.getKey());
            if (!(entity instanceof EntityPlayer) || !entry.getValue().uuid.equals(entity.getUniqueID())
                || !eligible((EntityPlayer) entity, minecraft)) { iterator.remove(); continue; }
            EntityPlayer player = (EntityPlayer) entity;
            Observed observed = entry.getValue();
            int[] armor = new int[4];
            for (int slot = 0; slot < armor.length; slot++) {
                ItemStack stack = player.inventory.armorInventory[slot];
                armor[slot] = stack != null && stack.getItem() instanceof ItemArmor
                    ? ((ItemArmor) stack.getItem()).damageReduceAmount : 0;
            }
            ItemStack held = player.getHeldItem();
            double distance = observed.sampled ? Math.hypot(player.posX - observed.x, player.posZ - observed.z) : 0D;
            if (observed.armor.observe(armor, distance, held != null && held.getItem() instanceof ItemArmor,
                    config.detection.autoArmor && player.ticksExisted > 60 && now - observed.created > 3000L, now)) {
                alerts.reportPlayerCheck(player, "AutoArmor", "repeated armor upgrades while moving without holding armor; server equipment changes can look similar");
            }
            observed.x = player.posX;
            observed.z = player.posZ;
            observed.sampled = true;
        }
    }

    public void onPacket(Object packet) {
        if (!(packet instanceof S14PacketEntity || packet instanceof S18PacketEntityTeleport
            || packet instanceof S08PacketPlayerPosLook || packet instanceof S03PacketTimeUpdate)) return;
        final long received = now(), expected = generation;
        Minecraft.getMinecraft().addScheduledTask(() -> {
            Minecraft minecraft = Minecraft.getMinecraft();
            if (expected != generation || world == null || world != minecraft.theWorld || !config.detection.anticheat) return;
            if (now() - received > 200L || lastTick == 0L || now() - lastTick > 250L) { clear(); return; }
            if (packet instanceof S08PacketPlayerPosLook) { clear(); return; }
            if (packet instanceof S03PacketTimeUpdate) { serverTime = received; return; }
            if (packet instanceof S18PacketEntityTeleport) {
                players.remove(((S18PacketEntityTeleport) packet).getEntityId());
                return;
            }
            S14PacketEntity movement = (S14PacketEntity) packet;
            Entity entity = movement.getEntity(world);
            if (!(entity instanceof EntityPlayer) || !eligible((EntityPlayer) entity, minecraft)) return;
            EntityPlayer player = (EntityPlayer) entity;
            Observed observed = players.get(player.getEntityId());
            if (observed == null || !observed.uuid.equals(player.getUniqueID())) {
                observed = new Observed(player.getUniqueID(), received);
                players.put(player.getEntityId(), observed);
            }
            if (!(movement instanceof S14PacketEntity.S15PacketEntityRelMove
                || movement instanceof S14PacketEntity.S17PacketEntityLookMove)) return;
            observed.lastMove = received;
        });
    }

    static boolean illegalPitch(float pitch) { return !Float.isFinite(pitch) || pitch < -90F || pitch > 90F; }

    private static boolean eligible(EntityPlayer player, Minecraft minecraft) {
        if (minecraft.thePlayer == null || minecraft.getNetHandler() == null || player == minecraft.thePlayer
            || !player.isEntityAlive() || player.isSpectator() || player.isRiding() || player.isPlayerSleeping()
            || player.getDistanceSqToEntity(minecraft.thePlayer) > 48D * 48D) return false;
        NetworkPlayerInfo info = minecraft.getNetHandler().getPlayerInfo(player.getUniqueID());
        return info != null && (info.getGameType() == WorldSettings.GameType.SURVIVAL
            || info.getGameType() == WorldSettings.GameType.ADVENTURE);
    }

    public void clear() { generation++; world = null; lastTick = 0L; serverTime = -1L; players.clear(); }
    private static long now() { return TimeUnit.NANOSECONDS.toMillis(System.nanoTime()); }

    private static final class Observed {
        final UUID uuid;
        final long created;
        final AutoArmorTiming armor = new AutoArmorTiming();
        long lastMove = -1L;
        double x, z;
        boolean sampled;
        Observed(UUID uuid, long created) { this.uuid = uuid; this.created = created; }
    }
}
