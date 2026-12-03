package dev.myah.alert;

import dev.myah.config.MyahConfig;
import java.util.concurrent.TimeUnit;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S22PacketMultiBlockChange;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.network.play.server.S25PacketBlockBreakAnim;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.potion.Potion;
import net.minecraft.util.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;

/** Passive, client-side mining advisory based on identified animation and confirmed block updates. */
public final class FastMineCheck {
    private final MyahConfig config;
    private final MovementAnomalyService alerts;
    private final FastMineTiming timing = new FastMineTiming();
    private volatile long generation;
    private World world;
    private long lastTick;

    public FastMineCheck(MyahConfig config, MovementAnomalyService alerts) { this.config = config; this.alerts = alerts; }

    public void tick(Minecraft minecraft) {
        long now = now();
        if (world != minecraft.theWorld || (lastTick != 0L && now - lastTick > 250L)
            || !config.detection.anticheat || !config.detection.fastMine) clear();
        world = minecraft.theWorld;
        lastTick = now;
        timing.prune(now);
    }

    /** Called by the existing network observer; world access stays on Minecraft's client thread. */
    public void onPacket(Object packet) {
        if (!(packet instanceof S25PacketBlockBreakAnim || packet instanceof S23PacketBlockChange
            || packet instanceof S22PacketMultiBlockChange || packet instanceof S27PacketExplosion)) return;
        final long received = now(), expectedGeneration = generation;
        Minecraft.getMinecraft().addScheduledTask(() -> {
            if (generation != expectedGeneration || !config.detection.anticheat || !config.detection.fastMine
                || world == null || world != Minecraft.getMinecraft().theWorld) return;
            if (lastTick != 0L && now() - lastTick > 250L) { clear(); return; }
            if (packet instanceof S27PacketExplosion) { timing.clear(); return; }
            if (packet instanceof S25PacketBlockBreakAnim) {
                S25PacketBlockBreakAnim value = (S25PacketBlockBreakAnim) packet;
                progress(value.getBreakerId(), value.getPosition(), value.getProgress(), received);
            } else if (packet instanceof S23PacketBlockChange) {
                S23PacketBlockChange value = (S23PacketBlockChange) packet;
                changed(value.getBlockPosition(), value.getBlockState(), received);
            } else {
                for (S22PacketMultiBlockChange.BlockUpdateData change : ((S22PacketMultiBlockChange) packet).getChangedBlocks()) {
                    changed(change.getPos(), change.getBlockState(), received);
                }
            }
        });
    }

    private void progress(int entity, BlockPos position, int stage, long received) {
        Entity value = world.getEntityByID(entity);
        if (!(value instanceof EntityPlayer)) return;
        EntityPlayer player = (EntityPlayer) value;
        if (!eligible(player, position)) return;
        timing.progress(entity, position, stage, expectedTicks(player, position), received);
    }

    private void changed(BlockPos position, IBlockState state, long received) {
        if (state.getBlock().getMaterial() != Material.air) { timing.cancel(position); return; }
        Integer entity = timing.completed(position, received);
        if (entity == null) return;
        Entity value = world.getEntityByID(entity);
        if (value instanceof EntityPlayer && eligible((EntityPlayer) value, position)) {
            alerts.reportFastMine((EntityPlayer) value);
        }
    }

    private boolean eligible(EntityPlayer player, BlockPos position) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (player == minecraft.thePlayer || !player.isEntityAlive() || player.isSpectator() || !world.isBlockLoaded(position)
            || player.getDistanceSq(position.getX() + .5D, position.getY() + .5D, position.getZ() + .5D) > 36D
            || minecraft.getNetHandler() == null) return false;
        NetworkPlayerInfo info = minecraft.getNetHandler().getPlayerInfo(player.getUniqueID());
        return info != null && (info.getGameType() == WorldSettings.GameType.SURVIVAL || info.getGameType() == WorldSettings.GameType.ADVENTURE);
    }

    private int expectedTicks(EntityPlayer player, BlockPos position) {
        Block block = world.getBlockState(position).getBlock();
        float hardness = block.getBlockHardness(world, position);
        ItemStack held = player.getHeldItem();
        float speed = held == null ? 1F : held.getStrVsBlock(block);
        int efficiency = held == null ? 0 : EnchantmentHelper.getEnchantmentLevel(Enchantment.efficiency.effectId, held);
        int haste = player.isPotionActive(Potion.digSpeed) ? player.getActivePotionEffect(Potion.digSpeed).getAmplifier() : -1;
        return conservativeTicks(hardness, speed, efficiency, haste);
    }

    static int conservativeTicks(float hardness, float toolSpeed, int efficiency, int hasteAmplifier) {
        if (!Float.isFinite(hardness) || hardness <= 0F || !Float.isFinite(toolSpeed) || toolSpeed <= 0F) return 0;
        double speed = toolSpeed;
        if (speed > 1D && efficiency > 0) speed += (double) efficiency * efficiency + 1D;
        // Permit at least Haste II, successful harvesting, and grounded/dry speed.
        // Ignore fatigue, water, and airborne penalties rather than overestimating mining time.
        speed *= 1D + .2D * (Math.max(1, hasteAmplifier) + 1D);
        return (int) Math.ceil(hardness * 30D / speed);
    }

    public void clear() { generation++; timing.clear(); world = null; lastTick = 0L; }
    private static long now() { return TimeUnit.NANOSECONDS.toMillis(System.nanoTime()); }
}
