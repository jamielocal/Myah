package dev.myah.alert;

import dev.myah.config.MyahConfig;
import java.util.function.BooleanSupplier;

/** Tick-for-tick rules from the supplied AntiCheatModule, independent of game event plumbing. */
final class ObserverChecks {

    static final class Observation {
        int tick, swing, hurtTime;
        double x, y, z, dx, dy, dz, distanceSq;
        float yaw, previousYaw, pitch, previousPitch;
        boolean belowAir, swinging, blocking, sprinting, using, riding, inWater, sneaking, holdingBlock, fishingRod, creative;
    }

    static final class Flag {
        final String check, detail;
        Flag(String check, String detail) { this.check = check; this.detail = detail; }
    }

    static final class Tracker {
        int quickSwings, lastPitchTick, lastSwing, lastMoveTick, yawTicks, restTicks, sprintTicks;
        int lastRestTicks, lastSprintTicks, lastStopUsingTick, lastFallingTicks, lastDeltaYTick, stillTicks;
        int lastBreakAnim = -1;
        int lastSneakTick, swingBlockTicks, useSprintTicks, lastHorizontalMoveTick;
        int perfectSneaks, fallingTicks, scaffoldTicks, horizontalTicks;
        boolean wasUsing, wasSneaking;
        double maxHorizontal;
        double[] fallStart;

        void update(Observation player) {
            int tick = player.tick;
            maxHorizontal = Math.max(Math.abs(player.dx), Math.abs(player.dz));
            if (maxHorizontal == 0D && player.dy == 0D) restTicks++;
            else { restTicks = 0; lastMoveTick = tick; }
            if (maxHorizontal >= .07D) { horizontalTicks++; lastHorizontalMoveTick = tick; }
            else horizontalTicks = 0;
            if (Math.abs(player.dy) >= .1D) lastDeltaYTick = tick;
            fallingTicks = player.dy < 0D && player.belowAir ? fallingTicks + 1 : 0;
            if (player.sneaking) lastSneakTick = tick;
            if (player.pitch != player.previousPitch) lastPitchTick = tick;
            if (!player.using && wasUsing) lastStopUsingTick = tick;
            yawTicks = Math.abs(player.yaw - player.previousYaw) >= 1F ? yawTicks + 1 : 0;
            swingBlockTicks = player.swinging && player.blocking ? swingBlockTicks + 1 : 0;
            sprintTicks = player.sprinting ? sprintTicks + 1 : 0;
            useSprintTicks = player.sprinting && player.using && !player.riding && !player.inWater ? useSprintTicks + 1 : 0;
            if (player.swinging && player.pitch >= 65F && player.holdingBlock) {
                scaffoldTicks = horizontalTicks >= 15 ? scaffoldTicks + 1 : 0;
                if (player.swing == 1) perfectSneaks = !wasSneaking && player.sneaking ? perfectSneaks + 1 : 0;
            } else { perfectSneaks = 0; scaffoldTicks = 0; }
            if (player.swinging && (lastBreakAnim == -1 || lastBreakAnim == 255)) {
                if (player.swing == 0) quickSwings = lastSwing == 3 ? quickSwings + 1 : 0;
            } else quickSwings = 0;
            stillTicks = !player.sneaking && !player.swinging && maxHorizontal == 0D && player.dy == 0D
                && player.yaw == player.previousYaw && player.pitch == player.previousPitch ? stillTicks + 1 : 0;
        }

        void endTick(Observation player) {
            lastRestTicks = restTicks;
            lastSprintTicks = sprintTicks;
            lastFallingTicks = fallingTicks;
            wasSneaking = player.sneaking;
            lastSwing = player.swing;
            wasUsing = player.using;
        }
    }

    static Flag evaluate(MyahConfig.Detection config, Observation player, Tracker tracker, BooleanSupplier airColumn) {
        return evaluate(config, player, tracker, airColumn, true);
    }

    static Flag evaluate(MyahConfig.Detection config, Observation player, Tracker tracker,
                         BooleanSupplier airColumn, boolean noFallAllowed) {
        int tick = player.tick;
        if (!noFallAllowed) tracker.fallStart = null;
        if (config.aimAssist && player.pitch > -80F && player.pitch < 80F && tracker.yawTicks >= 25
            && tick - tracker.lastPitchTick >= 25) return flag("AimAssist", tracker.yawTicks + " ticks");
        if (config.autoClicker && !player.creative && tracker.quickSwings >= 10 && player.distanceSq < 700D
            && !player.fishingRod) return flag("AutoClicker", tracker.quickSwings + " swings");
        if (config.autoBlock && tracker.swingBlockTicks >= 15) return flag("AutoBlock", tracker.swingBlockTicks + " ticks");
        if (config.legitScaffold && tracker.perfectSneaks >= 3) return flag("LegitScaffold", tracker.perfectSneaks + " sneaks");
        if (config.noFall && noFallAllowed) {
            if (tracker.stillTicks == 10 && player.belowAir) tracker.fallStart = new double[]{player.x, player.y, player.z};
            if (tracker.fallStart != null) {
                if (player.hurtTime != 0) tracker.fallStart = null;
                else if (tracker.lastFallingTicks > 0 && tracker.lastFallingTicks < 6 && !player.belowAir) {
                    double dx = player.x - tracker.fallStart[0], dz = player.z - tracker.fallStart[2];
                    double dy = player.y - tracker.fallStart[1];
                    tracker.fallStart = null;
                    if (dx * dx + dz * dz < 144D && dy <= -5D) return flag("NoFall", String.format("%.1fm", dy));
                }
            }
        }
        if (config.noSlow && tracker.useSprintTicks >= 11 && tracker.maxHorizontal >= .08D
            && tick - tracker.lastStopUsingTick >= 35) return flag("NoSlow", tracker.useSprintTicks + " ticks");
        if (config.scaffold && tracker.scaffoldTicks > 0 && tick - tracker.lastSneakTick >= 25
            && (tick - tracker.lastDeltaYTick >= 20 || tracker.scaffoldTicks > 25) && airColumn.getAsBoolean()) {
            return flag("Scaffold", tracker.scaffoldTicks + " ticks");
        }
        if (config.protocol && Math.abs(player.pitch) >= 92F) return flag("Protocol", "pitch:" + player.pitch);
        return null;
    }

    static boolean fastMineStage(int stage) { return stage > 4 && stage < 10; }
    private static Flag flag(String check, String detail) { return new Flag(check, detail); }
    private ObserverChecks() { }
}
