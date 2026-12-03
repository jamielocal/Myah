package dev.myah.alert;

import dev.myah.config.MyahConfig;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.block.Block;
import net.minecraft.block.BlockAir;
import net.minecraft.block.BlockBush;
import net.minecraft.block.BlockLeaves;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.network.play.server.S25PacketBlockBreakAnim;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

/** Observer-only port of the user-supplied ovr AntiCheatModule. Never cancels or sends packets. */
public final class PortedAntiCheatService {
    private final MyahConfig config;
    private final MovementAnomalyService alerts;
    private final Predicate<String> friend;
    private final Map<UUID, ObserverChecks.Tracker> trackers = new HashMap<UUID, ObserverChecks.Tracker>();
    private final ObserverMiningState mining = new ObserverMiningState();
    private final Map<Integer, Long> joined = new HashMap<Integer, Long>();
    private final ObserverAlertPolicy policy = new ObserverAlertPolicy();
    private World world;
    private boolean enabled;
    private volatile long generation;

    public PortedAntiCheatService(MyahConfig config, MovementAnomalyService alerts, Predicate<String> friend) {
        this.config = config;
        this.alerts = alerts;
        this.friend = friend;
    }

    public void preTick(Minecraft minecraft) {
        if (world != minecraft.theWorld || enabled != config.detection.anticheat) clear();
        world = minecraft.theWorld;
        enabled = config.detection.anticheat;
        if (!enabled || world == null || minecraft.thePlayer == null) return;
        boolean skyWars = isSkyWars(minecraft);
        for (EntityPlayer player : world.playerEntities) {
            if (!joined.containsKey(player.getEntityId())) joined.put(player.getEntityId(), System.currentTimeMillis());
            if (ignored(player, minecraft)) continue;
            ObserverChecks.Tracker tracker = trackers.get(player.getUniqueID());
            if (tracker == null) tracker = new ObserverChecks.Tracker();
            ObserverChecks.Observation observation = observe(player, minecraft);
            tracker.update(observation);
            ObserverChecks.Flag result = ObserverChecks.evaluate(config.detection, observation, tracker,
                () -> airColumn(player), !skyWars);
            if (result != null) flag(player, result.check, result.detail, minecraft);
            tracker.endTick(observation);
            trackers.put(player.getUniqueID(), tracker);
        }
    }

    static boolean isSkyWars(Minecraft minecraft) {
        if (minecraft.theWorld == null) return false;
        net.minecraft.scoreboard.ScoreObjective objective = minecraft.theWorld.getScoreboard().getObjectiveInDisplaySlot(1);
        if (objective == null) return false;
        String title = EnumChatFormatting.getTextWithoutFormattingCodes(objective.getDisplayName() == null ? "" : objective.getDisplayName())
            .toLowerCase(java.util.Locale.ROOT).replace(" ", "");
        return title.contains("skywars");
    }

    /** Queue ahead of vanilla's handler so block removals still see the old world block. */
    public void onPacket(Object packet) {
        if (!(packet instanceof S23PacketBlockChange || packet instanceof S25PacketBlockBreakAnim)) return;
        final long expected = generation;
        Minecraft.getMinecraft().addScheduledTask(() -> {
            Minecraft minecraft = Minecraft.getMinecraft();
            if (expected != generation || !config.detection.anticheat || world == null || world != minecraft.theWorld) return;
            if (packet instanceof S25PacketBlockBreakAnim) {
                S25PacketBlockBreakAnim animation = (S25PacketBlockBreakAnim) packet;
                Entity entity = world.getEntityByID(animation.getBreakerId());
                if (!(entity instanceof EntityPlayer)) return;
                ObserverChecks.Tracker tracker = trackers.get(entity.getUniqueID());
                if (tracker == null) return;
                tracker.lastBreakAnim = animation.getProgress();
                mining.animation(entity.getUniqueID(), animation.getBreakerId(), animation.getPosition(), animation.getProgress());
                return;
            }
            S23PacketBlockChange change = (S23PacketBlockChange) packet;
            if (!(change.getBlockState().getBlock() instanceof BlockAir)) return;
            BlockPos position = change.getBlockPosition();
            Block previous = world.getBlockState(position).getBlock();
            if (excludedBlock(previous)) return;
            EntityPlayer breaker = null;
            ObserverMiningState.Animation animation = mining.completed(position);
            if (animation != null) {
                Entity entity = world.getEntityByID(animation.entity);
                if (entity instanceof EntityPlayer) {
                    breaker = (EntityPlayer) entity;
                    if (config.detection.fastMine && ObserverChecks.fastMineStage(animation.stage)) {
                        flag(breaker, "FastMine", "stage:" + animation.stage, minecraft);
                    }
                }
            }
        });
    }

    private boolean ignored(EntityPlayer player, Minecraft minecraft) {
        if (player == minecraft.thePlayer || player.deathTime != 0 || friend.test(player.getName())
            || ignoredName(player.getName(), config.detection.ignoredPlayers)) return true;
        if (!config.detection.ignoreBots) return false;
        String name = player.getName();
        if (player.isDead || name == null || name.trim().isEmpty() || name.contains(" ")) return true;
        if (config.detection.botTabList && minecraft.getNetHandler() != null) {
            boolean present = false;
            for (NetworkPlayerInfo info : minecraft.getNetHandler().getPlayerInfoMap()) {
                if (info.getGameProfile() != null && name.equals(info.getGameProfile().getName())) { present = true; break; }
            }
            if (!present) return true;
        }
        Long at = joined.get(player.getEntityId());
        return config.detection.botDelaySeconds > 0F && at != null
            && System.currentTimeMillis() - at < (long) (config.detection.botDelaySeconds * 1000F);
    }

    static boolean ignoredName(String name, String names) {
        if (name == null || names == null) return false;
        for (String value : names.split("[,\\s]+")) if (name.equalsIgnoreCase(value)) return true;
        return false;
    }

    static boolean excludedBlock(Block block) {
        return block == Blocks.air || block == Blocks.bed || block == Blocks.ladder
            || block instanceof BlockBush || block instanceof BlockLeaves;
    }

    private static ObserverChecks.Observation observe(EntityPlayer player, Minecraft minecraft) {
        ObserverChecks.Observation result = new ObserverChecks.Observation();
        result.tick = player.ticksExisted;
        result.swing = player.swingProgressInt;
        result.hurtTime = player.hurtTime;
        result.x = player.posX; result.y = player.posY; result.z = player.posZ;
        result.dx = player.posX - player.lastTickPosX;
        result.dy = player.posY - player.lastTickPosY;
        result.dz = player.posZ - player.lastTickPosZ;
        result.yaw = player.rotationYaw; result.previousYaw = player.prevRotationYaw;
        result.pitch = player.rotationPitch; result.previousPitch = player.prevRotationPitch;
        result.distanceSq = minecraft.thePlayer.getDistanceSqToEntity(player);
        result.belowAir = player.worldObj.getBlockState(new BlockPos(MathHelper.floor_double(player.posX),
            MathHelper.floor_double(player.posY - 1D), MathHelper.floor_double(player.posZ))).getBlock() == Blocks.air;
        result.swinging = player.isSwingInProgress;
        result.blocking = player.isBlocking(); result.sprinting = player.isSprinting(); result.using = player.isUsingItem();
        result.riding = player.isRiding(); result.inWater = player.isInWater(); result.sneaking = player.isSneaking();
        ItemStack held = player.getHeldItem();
        result.holdingBlock = held != null && held.getItem() instanceof ItemBlock;
        result.fishingRod = held != null && held.getItem() == Items.fishing_rod;
        // Despite its name, source isAdventure() calls GameType.isCreative() in these mappings.
        result.creative = minecraft.playerController != null && minecraft.playerController.getCurrentGameType().isCreative();
        return result;
    }

    private static boolean airColumn(EntityPlayer player) {
        BlockPos position = player.getPosition().down(2);
        for (int count = 0; count < 4; count++) {
            if (!(player.worldObj.getBlockState(position).getBlock() instanceof BlockAir)) return false;
            position = position.down();
        }
        return true;
    }

    private void flag(EntityPlayer player, String type, String detail, Minecraft minecraft) {
        if (minecraft.thePlayer == null || ignored(player, minecraft)) return;
        long now = System.currentTimeMillis();
        if (!policy.allow(player.getUniqueID(), type, config.detection.flagIntervalSeconds, now)) return;
        alerts.reportObserver(player, type, detail, minecraft.thePlayer.getDistanceToEntity(player), !config.detection.hideChatAlerts);
        if (policy.ping(config.detection.pingSound, now)) minecraft.thePlayer.playSound("random.orb", 1F, 1F);
    }

    public void clear() {
        generation++;
        trackers.clear(); mining.clear(); joined.clear(); policy.clear();
        world = null;
    }
}
