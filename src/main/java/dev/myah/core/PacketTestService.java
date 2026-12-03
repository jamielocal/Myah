package dev.myah.core;

import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.client.C0CPacketInput;
import net.minecraft.network.play.client.C13PacketPlayerAbilities;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;

/** Sends a randomized sequence for authorized protocol testing. */
public final class PacketTestService {
    public static boolean enabled;
    public static int minIntervalTicks = 5;
    public static int maxIntervalTicks = 40;
    public static final boolean[] packets = {true, true, true, true, true, true, true, false, false, false, false, false, false, false, false, false, false, false, false, false};
    private final Random random = new Random();
    private int ticksRemaining;

    public void tick(Minecraft mc) {
        if (!enabled || mc.thePlayer == null || mc.theWorld == null || mc.getNetHandler() == null) {
            ticksRemaining = 0;
            return;
        }
        if (ticksRemaining > 0 && --ticksRemaining > 0) return;
        ticksRemaining = minIntervalTicks + random.nextInt(maxIntervalTicks - minIntervalTicks + 1);
        Entity target = mc.pointedEntity != null ? mc.pointedEntity : mc.thePlayer;
        if (packets[0]) mc.getNetHandler().addToSendQueue(new C02PacketUseEntity(target, C02PacketUseEntity.Action.INTERACT));
        if (packets[7] && mc.pointedEntity != null) mc.getNetHandler().addToSendQueue(new C02PacketUseEntity(mc.pointedEntity, C02PacketUseEntity.Action.ATTACK));
        if (packets[1]) mc.getNetHandler().addToSendQueue(new C03PacketPlayer(mc.thePlayer.onGround));
        if (packets[2]) mc.getNetHandler().addToSendQueue(new C03PacketPlayer.C04PacketPlayerPosition(mc.thePlayer.posX, mc.thePlayer.getEntityBoundingBox().minY, mc.thePlayer.posZ, mc.thePlayer.onGround));
        if (packets[3]) mc.getNetHandler().addToSendQueue(new C03PacketPlayer.C05PacketPlayerLook(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch, mc.thePlayer.onGround));
        if (packets[4]) mc.getNetHandler().addToSendQueue(new C03PacketPlayer.C06PacketPlayerPosLook(mc.thePlayer.posX, mc.thePlayer.getEntityBoundingBox().minY, mc.thePlayer.posZ, mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch, mc.thePlayer.onGround));
        if (packets[5]) mc.getNetHandler().addToSendQueue(new C07PacketPlayerDigging(C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
        if (mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            BlockPos pos = mc.objectMouseOver.getBlockPos();
            EnumFacing face = mc.objectMouseOver.sideHit;
            if (packets[8]) mc.getNetHandler().addToSendQueue(new C07PacketPlayerDigging(C07PacketPlayerDigging.Action.START_DESTROY_BLOCK, pos, face));
            if (packets[9]) mc.getNetHandler().addToSendQueue(new C07PacketPlayerDigging(C07PacketPlayerDigging.Action.ABORT_DESTROY_BLOCK, pos, face));
            if (packets[10]) mc.getNetHandler().addToSendQueue(new C07PacketPlayerDigging(C07PacketPlayerDigging.Action.STOP_DESTROY_BLOCK, pos, face));
        }
        if (packets[6]) mc.getNetHandler().addToSendQueue(new C08PacketPlayerBlockPlacement(mc.thePlayer.getHeldItem()));
        if (packets[11]) mc.getNetHandler().addToSendQueue(new C09PacketHeldItemChange(mc.thePlayer.inventory.currentItem));
        if (packets[12]) mc.getNetHandler().addToSendQueue(new C0APacketAnimation());
        if (packets[13]) mc.getNetHandler().addToSendQueue(new C0BPacketEntityAction(mc.thePlayer, C0BPacketEntityAction.Action.START_SNEAKING));
        if (packets[14]) mc.getNetHandler().addToSendQueue(new C0BPacketEntityAction(mc.thePlayer, C0BPacketEntityAction.Action.STOP_SNEAKING));
        if (packets[15]) mc.getNetHandler().addToSendQueue(new C0BPacketEntityAction(mc.thePlayer, C0BPacketEntityAction.Action.START_SPRINTING));
        if (packets[16]) mc.getNetHandler().addToSendQueue(new C0BPacketEntityAction(mc.thePlayer, C0BPacketEntityAction.Action.STOP_SPRINTING));
        if (packets[17]) mc.getNetHandler().addToSendQueue(new C0CPacketInput(mc.thePlayer.movementInput.moveStrafe, mc.thePlayer.movementInput.moveForward, mc.thePlayer.movementInput.jump, mc.thePlayer.movementInput.sneak));
        if (packets[18]) mc.getNetHandler().addToSendQueue(new C13PacketPlayerAbilities(mc.thePlayer.capabilities));
        if (packets[19]) mc.getNetHandler().addToSendQueue(new C16PacketClientStatus(C16PacketClientStatus.EnumState.REQUEST_STATS));
    }
}
