package dev.myah.bedwars;

import dev.myah.alert.EquipmentGameCheck;
import dev.myah.chat.MyahChat;
import dev.myah.config.MyahConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.util.BlockPos;
import net.minecraft.world.World;

/** Finds the local player's own bed near their spawn and tracks whether it still stands, for the HUD. */
public final class BedTrackerService {
    /** Chunks around spawn usually arrive within a second of the teleport. */
    private static final long FIRST_SCAN_DELAY_MS = 1000L;
    /** Retry cadence while nothing (or only a lone half) was found; a full pass is cheap. */
    private static final long RESCAN_INTERVAL_MS = 1000L;
    /** The spawn anchor is only trusted right after the match starts, before the player walks off. */
    private static final long ANCHOR_WINDOW_MS = 5000L;

    private long match = Long.MIN_VALUE;
    private World world;
    private BlockPos anchor;
    private BedFootSearch.Bed bed;
    private long scanAt;
    private boolean active;
    private boolean destroyed;
    private boolean announced;

    public void tick(Minecraft minecraft, EquipmentGameCheck game, MyahConfig.BedTrackerPanel config) {
        if (!config.enabled || !game.isAllowed() || minecraft.theWorld == null || minecraft.thePlayer == null) {
            active = false;
            if (!config.enabled || minecraft.theWorld == null || game.match() != match) reset();
            return;
        }
        active = true;
        long now = System.currentTimeMillis();
        if (match != game.match()) {
            reset();
            active = true;
            match = game.match();
        }
        if (world != minecraft.theWorld) {
            // Same match but a new world object (rejoin, limbo bounce): keep the spawn anchor, drop block results.
            world = minecraft.theWorld;
            bed = null;
            destroyed = false;
            scanAt = now + FIRST_SCAN_DELAY_MS;
        }
        long elapsed = game.elapsedMillis(now);
        if (anchor == null && (elapsed < 0L || elapsed <= ANCHOR_WINDOW_MS)) {
            anchor = minecraft.thePlayer.getPosition();
            scanAt = now + FIRST_SCAN_DELAY_MS;
        }
        if (anchor != null && (bed == null || !bed.complete) && !destroyed && now >= scanAt) scan(minecraft, now);
        if (bed != null) destroyed = isDestroyed(minecraft.theWorld, bed);
    }

    private void scan(Minecraft minecraft, long now) {
        BedWorldScanner.Pass pass = BedWorldScanner.scan(minecraft.theWorld, anchor);
        scanAt = now + RESCAN_INTERVAL_MS;
        if (pass.bed == null) return;
        // Never let a lone half replace a complete bed we already have.
        if (bed != null && bed.complete && !pass.bed.complete) return;
        bed = pass.bed;
        if (!announced && bed.complete) {
            announced = true;
            MyahChat.info(String.format("Found your bed at (%d, %d, %d).", bed.foot.getX(), bed.foot.getY(), bed.foot.getZ()));
            if (minecraft.thePlayer != null) minecraft.thePlayer.playSound("note.pling", 1F, 1F);
        }
    }

    /**
     * Destroyed once every loaded half is gone. Unloaded halves are unknown, so a bed out of view keeps its
     * last state instead of flickering to destroyed when its chunk unloads.
     */
    static boolean isDestroyed(World world, BedFootSearch.Bed bed) {
        boolean footLoaded = world.isBlockLoaded(bed.foot), headLoaded = world.isBlockLoaded(bed.head);
        if (!footLoaded && !headLoaded) return false;
        boolean foot = footLoaded && BedWorldScanner.isHalf(world, bed.foot, false, bed.facing);
        boolean head = headLoaded && BedWorldScanner.isHalf(world, bed.head, true, bed.facing);
        return !foot && !head;
    }

    public void findHere(Minecraft minecraft, EquipmentGameCheck game) {
        if (!game.isAllowed() || minecraft.thePlayer == null || minecraft.theWorld == null) {
            MyahChat.info("Bed Tracker | Join a live BedWars game to find your bed.");
            return;
        }
        reset();
        match = game.match();
        world = minecraft.theWorld;
        anchor = minecraft.thePlayer.getPosition();
        scanAt = 0L;
        MyahChat.info("Bed Tracker | Searching for your bed near this position.");
    }

    public boolean active() { return active; }
    public boolean hasBed(Minecraft minecraft) { return bed != null && !destroyed; }
    public String text(Minecraft minecraft) {
        if (!active) return "Waiting for BedWars";
        if (bed == null) return "Finding your bed...";
        if (destroyed) return "Bed destroyed";
        int distance = (int) minecraft.thePlayer.getDistance(bed.centerX(), bed.centerY(), bed.centerZ()) + 1;
        return "Bed: true | Distance: " + distance + "m" + (distance >= 128 ? "  ⚠" : "");
    }

    public void reset() {
        match = Long.MIN_VALUE;
        world = null;
        anchor = null;
        bed = null;
        scanAt = 0L;
        active = destroyed = announced = false;
    }
}
