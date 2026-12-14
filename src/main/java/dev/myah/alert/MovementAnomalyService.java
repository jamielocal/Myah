package dev.myah.alert;

import dev.myah.chat.MyahChat;
import dev.myah.config.MyahConfig;
import dev.myah.notification.NotificationManager;
import dev.myah.notification.NotificationType;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;

/** Private visual advisories for movement, combat, placement, and packet-state anomalies. */
public final class MovementAnomalyService {
    private static final long SAMPLE_GAP_MS = 250L;
    private static final long BED_SWING_WINDOW_MS = 3000L;
    private static final int BED_SWINGS_REQUIRED = 2;

    private final MyahConfig config;
    private final NotificationManager notifications;
    private final AnticheatMemoryService memory;
    private final java.util.function.BiConsumer<String, String> party;
    private final Map<UUID, Sample> samples = new HashMap<UUID, Sample>();
    private final Map<String, Long> alerts = new HashMap<String, Long>();
    private java.util.function.Predicate<EntityPlayer> ignored = player -> false;

    /** Players matching this predicate (teammates while Teams is on) never raise alerts. */
    public void ignore(java.util.function.Predicate<EntityPlayer> ignored) {
        this.ignored = ignored == null ? player -> false : ignored;
    }

    public MovementAnomalyService(MyahConfig config, NotificationManager notifications) {
        this(config, notifications, null, (category, message) -> { });
    }

    public MovementAnomalyService(MyahConfig config, NotificationManager notifications,
                                 AnticheatMemoryService memory, java.util.function.BiConsumer<String, String> party) {
        this.config = config;
        this.notifications = notifications;
        this.memory = memory;
        this.party = party;
    }

    public void observe(EntityPlayer player) {
        if (!config.detection.anticheat || player == null || player.worldObj == null || ignored.test(player)) return;
        UUID id = player.getUniqueID();
        Sample previous = samples.get(id);
        Sample current = new Sample(player);
        samples.put(id, current);
        if (previous == null) return;
        if (current.world != previous.world || current.ticksExisted - previous.ticksExisted != 1
            || current.at - previous.at > SAMPLE_GAP_MS || current.teleportedFrom(previous)) {
            return;
        }

        if (config.detection.stasis) {
            current.stasis = previous.stasis;
            if (current.stasis.observe(current.x, current.y, current.z, stasisEligible(player) && overVoid(player))) {
                alert(player, "Stasis", "motionless over the void for more than 20 ticks; may also be lag");
            }
        }

        // A swing starts on one tick only, so the count has to be carried across the ticks between swings.
        current.bedSwings = previous.bedSwings;
        current.lastBedSwingAt = previous.lastBedSwingAt;
        if (current.swingStarted(previous)) {
            current.bedSwings = nextBedSwings(previous.bedSwings, previous.lastBedSwingAt, current.at,
                distantBed(player) && !swingHasTarget(player));
            current.lastBedSwingAt = current.at;
        }
        if (current.bedSwings >= BED_SWINGS_REQUIRED) {
            current.bedSwings = 0;
            alert(player, "BedNuker", "repeated swings near a distant bed");
        }
    }

    /** Consecutive suspicious swings close together; any ordinary swing or a long pause starts over. */
    static int nextBedSwings(int swings, long lastAt, long now, boolean suspicious) {
        if (!suspicious) return 0;
        return now - lastAt <= BED_SWING_WINDOW_MS ? swings + 1 : 1;
    }

    /** Swinging at a block in front (mining, placing) or at a nearby player is ordinary play. */
    private static boolean swingHasTarget(EntityPlayer player) {
        Vec3 eyes = player.getPositionEyes(1F);
        Vec3 look = player.getLook(1F);
        MovingObjectPosition block = player.worldObj.rayTraceBlocks(eyes,
            eyes.addVector(look.xCoord * 4.5D, look.yCoord * 4.5D, look.zCoord * 4.5D));
        if (block != null && block.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) return true;
        for (Object value : player.worldObj.playerEntities) if (value instanceof EntityPlayer && value != player) {
            EntityPlayer other = (EntityPlayer) value;
            if (!other.isEntityAlive() || player.getDistanceToEntity(other) > 6F) continue;
            Vec3 toward = other.getPositionEyes(1F).subtract(eyes).normalize();
            if (toward.dotProduct(look) > .8D) return true;
        }
        return false;
    }

    private static boolean stasisEligible(EntityPlayer player) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (!player.isEntityAlive() || player.onGround || player.isRiding() || player.isPlayerSleeping()
            || player.isInWater() || player.isInLava() || player.isOnLadder() || player.isSpectator()
            || player.capabilities.isCreativeMode || player.capabilities.isFlying || player.capabilities.allowFlying
            || minecraft.getNetHandler() == null) return false;
        NetworkPlayerInfo info = minecraft.getNetHandler().getPlayerInfo(player.getUniqueID());
        return info != null && (info.getGameType() == WorldSettings.GameType.SURVIVAL
            || info.getGameType() == WorldSettings.GameType.ADVENTURE);
    }

    private static boolean overVoid(EntityPlayer player) {
        return emptyBelow(player.posX, player.posY, player.posZ,
            position -> player.worldObj.isBlockLoaded(position) && player.worldObj.isAirBlock(position));
    }

    /** Unknown chunks and any non-air block reject the observation, including liquids and partial blocks. */
    static boolean emptyBelow(double x, double y, double z, Predicate<BlockPos> knownAir) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return false;
        int minX = (int) Math.floor(x - .35D), maxX = (int) Math.floor(x + .35D);
        int minZ = (int) Math.floor(z - .35D), maxZ = (int) Math.floor(z + .35D);
        int top = Math.max(0, Math.min(255, (int) Math.floor(y)));
        for (int bx = minX; bx <= maxX; bx++) {
            for (int bz = minZ; bz <= maxZ; bz++) {
                for (int by = top; by >= 0; by--) {
                    if (!knownAir.test(new BlockPos(bx, by, bz))) return false;
                }
            }
        }
        return true;
    }

    /** Further than a bed can normally be broken from, but close enough for a nuker. */
    static boolean distantBedRange(double distance) { return distance > 4.25D && distance < 7.5D; }

    private boolean distantBed(EntityPlayer player) {
        int x = (int) Math.floor(player.posX), y = (int) Math.floor(player.posY), z = (int) Math.floor(player.posZ);
        for (int dx = -7; dx <= 7; dx++) for (int dy = -3; dy <= 3; dy++) for (int dz = -7; dz <= 7; dz++) {
            BlockPos position = new BlockPos(x + dx, y + dy, z + dz);
            if (player.worldObj.getBlockState(position).getBlock() == Blocks.bed
                && distantBedRange(player.getDistance(position.getX(), position.getY(), position.getZ()))) return true;
        }
        return false;
    }

    private void alert(EntityPlayer player, String type, String detail) {
        if (ignored.test(player)) return;
        String key = player.getUniqueID() + ":" + type;
        long now = System.currentTimeMillis();
        Long previous = alerts.get(key);
        if (previous != null && now - previous < 300000L) return;
        alerts.put(key, now);
        if (memory != null) memory.record(player.getUniqueID(), player.getName(), type);
        String message = dev.myah.chat.PlayerNames.colorize(player.getName()) + " — " + type + " (" + detail + ')';
        notifications.show("AntiCheat: " + type, message, NotificationType.WARNING, "anticheat-" + key);
        MyahChat.info("AntiCheat | " + message);
        party.accept("AntiCheat", message);
    }

    void reportFastMine(EntityPlayer player) {
        alert(player, "Fast Mine", "three confirmed breaks substantially faster than a generous vanilla timing estimate");
    }

    void reportPlayerCheck(EntityPlayer player, String type, String detail) {
        alert(player, type, detail);
    }

    /** The port owns its exact configurable cooldown; do not apply this service's five-minute timer. */
    void reportObserver(EntityPlayer player, String type, String detail, double distance, boolean chat) {
        if (ignored.test(player)) return;
        if (memory != null) memory.record(player.getUniqueID(), player.getName(), type);
        String message = dev.myah.chat.PlayerNames.colorize(player.getName()) + " detected for " + type
            + " (" + detail + ") [" + String.format("%.1f", distance) + "m]";
        if (chat) MyahChat.info("AntiCheat | " + message);
        party.accept("AntiCheat", message);
    }

    void reportAim(EntityPlayer player, AimRotationTiming.Check check) {
        if (check == AimRotationTiming.Check.SNAP_ROTATIONS) {
            alert(player, "Snap Rotations", "repeated large aim steps followed by immediate settling on nearby players");
        } else {
            alert(player, "Aim Movement", "repeated extreme aim reversals ending on nearby players");
        }
    }

    public void clear() {
        samples.clear();
        alerts.clear();
    }

    private static final class Sample {
        final double x, y, z;
        final float yaw, pitch;
        final boolean swinging;
        final int ticksExisted;
        final long at;
        final World world;
        StasisTiming stasis = new StasisTiming();
        int bedSwings;
        long lastBedSwingAt;

        Sample(EntityPlayer player) {
            world = player.worldObj;
            x = player.posX;
            y = player.posY;
            z = player.posZ;
            yaw = player.rotationYaw;
            pitch = player.rotationPitch;
            swinging = player.isSwingInProgress;
            ticksExisted = player.ticksExisted;
            at = System.currentTimeMillis();
        }

        boolean teleportedFrom(Sample previous) {
            return Math.abs(x - previous.x) > 5D || Math.abs(y - previous.y) > 5D || Math.abs(z - previous.z) > 5D;
        }

        boolean swingStarted(Sample previous) { return swinging && !previous.swinging; }
    }
}
