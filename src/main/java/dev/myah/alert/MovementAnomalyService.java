package dev.myah.alert;

import dev.myah.chat.MyahChat;
import dev.myah.config.MyahConfig;
import dev.myah.notification.NotificationManager;
import dev.myah.notification.NotificationType;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;

/** Private visual advisories for movement, combat, placement, and packet-state anomalies. */
public final class MovementAnomalyService {
    private static final long SAMPLE_GAP_MS = 250L;
    private static final long SCAFFOLD_WINDOW_MS = 5000L;
    private static final int SCAFFOLD_PLACEMENTS_REQUIRED = 6;
    private static final int BRIDGE_BLOCKS_REQUIRED = 6;

    private final MyahConfig config;
    private final NotificationManager notifications;
    private final AnticheatMemoryService memory;
    private final java.util.function.BiConsumer<String, String> party;
    private final Map<UUID, Sample> samples = new HashMap<UUID, Sample>();
    private final Map<UUID, ArrayDeque<Long>> scaffoldPlacements = new HashMap<UUID, ArrayDeque<Long>>();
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
            scaffoldPlacements.remove(id);
            return;
        }

        if (config.detection.stasis) {
            current.stasis = previous.stasis;
            if (current.stasis.observe(current.x, current.y, current.z, stasisEligible(player) && overVoid(player))) {
                alert(player, "Stasis", "motionless over the void for more than 20 ticks; may also be lag");
            }
        }

        current.reach = current.swingStarted(previous) && suspiciousReach(player) ? previous.reach + 1 : 0;
        current.bedNuker = current.swingStarted(previous) && distantBed(player) ? previous.bedNuker + 1 : 0;
        if (current.reach >= 2) alert(player, "Reach", "repeated swings beyond visual reach");
        else if (current.bedNuker >= 2) alert(player, "BedNuker", "repeated swings near a distant bed");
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

    static boolean reachesBeyondVisualRange(double distance) { return distance > 4.25D && distance < 7.5D; }

    static boolean isScaffoldPosture(boolean ground, double horizontal, float pitch, boolean holdingBlock) {
        return ground && horizontal > .16D && pitch >= 65F && holdingBlock;
    }

    private boolean suspiciousReach(EntityPlayer player) {
        double nearest = Double.MAX_VALUE;
        for (Object value : player.worldObj.playerEntities) if (value instanceof EntityPlayer && value != player) {
            EntityPlayer target = (EntityPlayer) value;
            if (target.isEntityAlive() && !target.isInvisible()) nearest = Math.min(nearest, player.getDistanceToEntity(target));
        }
        return reachesBeyondVisualRange(nearest);
    }

    private boolean suspiciousScaffold(EntityPlayer player, Sample previous, Sample current) {
        double horizontal = horizontal(previous, player);
        boolean holdingBlock = player.getHeldItem() != null && player.getHeldItem().getItem() instanceof ItemBlock;
        if (!holdingBlock || horizontal < .12D) return false;
        float movementYaw = (float) (Math.toDegrees(Math.atan2(player.posZ - previous.z, player.posX - previous.x)) - 90D);
        float movementViewDifference = Math.abs(wrapped(current.yaw - movementYaw));
        boolean atypicalPlacementPosture = (!player.onGround && player.rotationPitch >= 55F)
            || movementViewDifference >= 95F;
        return atypicalPlacementPosture && hasNewSupportBlock(previous.blocks, current.blocks, player);
    }

    private static boolean hasNewSupportBlock(Map<BlockPos, Boolean> previous, Map<BlockPos, Boolean> current,
                                               EntityPlayer player) {
        int feetY = (int) Math.floor(player.posY);
        for (Map.Entry<BlockPos, Boolean> entry : current.entrySet()) {
            if (!entry.getValue()) continue;
            Boolean wasSolid = previous.get(entry.getKey());
            if (wasSolid == null || wasSolid.booleanValue()) continue;

            BlockPos position = entry.getKey();
            if (position.getY() < feetY - 2 || position.getY() > feetY) continue;
            double dx = position.getX() + .5D - player.posX;
            double dz = position.getZ() + .5D - player.posZ;
            if (dx * dx + dz * dz <= 1.8D * 1.8D) return true;
        }
        return false;
    }

    private static void prunePlacements(ArrayDeque<Long> placements, long now) {
        while (!placements.isEmpty() && now - placements.peekFirst() > SCAFFOLD_WINDOW_MS) placements.removeFirst();
    }

    static void recordScaffoldPlacement(ArrayDeque<Long> placements, long now, boolean suspicious, boolean bridge) {
        if (bridge) placements.clear();
        else if (suspicious) placements.addLast(now);
    }

    /** Six consecutive support cells ahead, using movement rather than the player's facing direction. */
    static boolean hasBridgeAhead(double x, double y, double z, double dx, double dz, Predicate<BlockPos> solid) {
        if (!Double.isFinite(dx) || !Double.isFinite(dz) || Math.hypot(dx, dz) < .0001D) return false;
        int feetY = (int) Math.floor(y);
        // The lower plane also covers a player hopping above an existing bridge.
        return bridgeAtHeight(x, z, dx, dz, feetY - 1, solid)
            || bridgeAtHeight(x, z, dx, dz, feetY - 2, solid);
    }

    private static boolean bridgeAtHeight(double x, double z, double dx, double dz, int y, Predicate<BlockPos> solid) {
        int blockX = (int) Math.floor(x), blockZ = (int) Math.floor(z);
        if (!solid.test(new BlockPos(blockX, y, blockZ))) return false;
        int stepX = dx > 0D ? 1 : dx < 0D ? -1 : 0;
        int stepZ = dz > 0D ? 1 : dz < 0D ? -1 : 0;
        double nextX = stepX == 0 ? Double.POSITIVE_INFINITY : ((stepX > 0 ? blockX + 1D : blockX) - x) / dx;
        double nextZ = stepZ == 0 ? Double.POSITIVE_INFINITY : ((stepZ > 0 ? blockZ + 1D : blockZ) - z) / dz;
        double intervalX = stepX == 0 ? Double.POSITIVE_INFINITY : 1D / Math.abs(dx);
        double intervalZ = stepZ == 0 ? Double.POSITIVE_INFINITY : 1D / Math.abs(dz);
        for (int count = 0; count < BRIDGE_BLOCKS_REQUIRED; count++) {
            // Walk each intersected grid cell so gaps on shallow diagonal paths are not skipped.
            double boundary = Math.min(nextX, nextZ);
            if (nextX <= boundary) { blockX += stepX; nextX += intervalX; }
            if (nextZ <= boundary) { blockZ += stepZ; nextZ += intervalZ; }
            if (!solid.test(new BlockPos(blockX, y, blockZ))) return false;
        }
        return true;
    }

    private static Map<BlockPos, Boolean> supportBlocks(EntityPlayer player) {
        Map<BlockPos, Boolean> blocks = new HashMap<BlockPos, Boolean>();
        int centerX = (int) Math.floor(player.posX);
        int centerY = (int) Math.floor(player.posY);
        int centerZ = (int) Math.floor(player.posZ);
        for (int x = centerX - 2; x <= centerX + 2; x++) {
            for (int y = centerY - 2; y <= centerY; y++) {
                for (int z = centerZ - 2; z <= centerZ + 2; z++) {
                    BlockPos position = new BlockPos(x, y, z);
                    boolean solid = player.worldObj.getBlockState(position).getBlock().getMaterial().isSolid();
                    blocks.put(position, Boolean.valueOf(solid));
                }
            }
        }
        return blocks;
    }

    private boolean distantBed(EntityPlayer player) {
        int x = (int) Math.floor(player.posX), y = (int) Math.floor(player.posY), z = (int) Math.floor(player.posZ);
        for (int dx = -7; dx <= 7; dx++) for (int dy = -3; dy <= 3; dy++) for (int dz = -7; dz <= 7; dz++) {
            BlockPos position = new BlockPos(x + dx, y + dy, z + dz);
            if (player.worldObj.getBlockState(position).getBlock() == Blocks.bed
                && reachesBeyondVisualRange(player.getDistance(position.getX(), position.getY(), position.getZ()))) return true;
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
        scaffoldPlacements.clear();
        alerts.clear();
    }

    private static float wrapped(float angle) {
        angle %= 360F;
        return angle >= 180F ? angle - 360F : angle < -180F ? angle + 360F : angle;
    }

    private static double horizontal(Sample previous, EntityPlayer player) {
        double x = player.posX - previous.x, z = player.posZ - previous.z;
        return Math.sqrt(x * x + z * z);
    }

    private static final class Sample {
        final double x, y, z;
        final float yaw, pitch;
        final boolean swinging;
        final int ticksExisted;
        final long at;
        final Map<BlockPos, Boolean> blocks;
        final World world;
        StasisTiming stasis = new StasisTiming();
        int reach, bedNuker, noSlow, autoBlock;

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
            blocks = supportBlocks(player);
        }

        boolean teleportedFrom(Sample previous) {
            return Math.abs(x - previous.x) > 5D || Math.abs(y - previous.y) > 5D || Math.abs(z - previous.z) > 5D;
        }

        boolean swingStarted(Sample previous) { return swinging && !previous.swinging; }
    }
}
