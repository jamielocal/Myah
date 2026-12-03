package dev.myah.bedwars;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;

/**
 * Pure bed-candidate resolver for one scan. Every observed bed half (head or foot) is normalized to its
 * foot position plus facing, so the two halves of one bed collapse into a single candidate. The nearest
 * complete bed (both halves seen with matching facing) to the origin wins; a lone half is only used when no
 * complete bed exists, because its partner may sit in a chunk the client has not received yet.
 */
final class BedFootSearch {
    static final int HORIZONTAL_RADIUS = 25;
    static final int VERTICAL_RADIUS = 10;

    private final BlockPos origin;
    private final Map<Long, Candidate> candidates = new LinkedHashMap<Long, Candidate>();

    BedFootSearch(BlockPos origin) { this.origin = origin; }

    BlockPos origin() { return origin; }

    /**
     * Records one bed half. Halves outside the search box are still accepted so a bed straddling the box edge
     * pairs up, but a bed only counts when at least one of its halves is inside the box.
     */
    void accept(BlockPos position, boolean head, EnumFacing facing) {
        if (position == null || facing == null || facing.getAxis() == EnumFacing.Axis.Y) return;
        BlockPos foot = head ? position.offset(facing.getOpposite()) : position;
        long key = foot.toLong() * 4L + facing.getHorizontalIndex();
        Candidate candidate = candidates.get(key);
        if (candidate == null) {
            candidate = new Candidate(foot, facing);
            candidates.put(key, candidate);
        }
        if (head) candidate.sawHead = true;
        else candidate.sawFoot = true;
    }

    /** Nearest bed, or null when nothing in range was seen. */
    Bed result() {
        Candidate best = null;
        for (Candidate candidate : candidates.values()) {
            if (!candidate.inRange(origin)) continue;
            if (best == null || better(candidate, best)) best = candidate;
        }
        return best == null ? null : new Bed(best.foot, best.foot.offset(best.facing), best.facing, best.complete());
    }

    int candidateCount() { return candidates.size(); }

    private boolean better(Candidate a, Candidate b) {
        if (a.complete() != b.complete()) return a.complete();
        double da = a.distanceSq(origin), db = b.distanceSq(origin);
        if (da != db) return da < db;
        // Deterministic tie-break so rescans never flip between equidistant beds.
        return Long.compare(a.foot.toLong(), b.foot.toLong()) < 0;
    }

    static boolean inBox(BlockPos origin, int x, int y, int z) {
        return Math.abs(x - origin.getX()) <= HORIZONTAL_RADIUS && Math.abs(z - origin.getZ()) <= HORIZONTAL_RADIUS
            && Math.abs(y - origin.getY()) <= VERTICAL_RADIUS && y >= 0 && y <= 255;
    }

    private static final class Candidate {
        final BlockPos foot;
        final EnumFacing facing;
        boolean sawFoot;
        boolean sawHead;

        Candidate(BlockPos foot, EnumFacing facing) { this.foot = foot; this.facing = facing; }

        boolean complete() { return sawFoot && sawHead; }

        boolean inRange(BlockPos origin) {
            BlockPos head = foot.offset(facing);
            return (sawFoot && inBox(origin, foot.getX(), foot.getY(), foot.getZ()))
                || (sawHead && inBox(origin, head.getX(), head.getY(), head.getZ()));
        }

        /** Squared distance from the origin to the bed's centre (between the halves), in doubled units. */
        double distanceSq(BlockPos origin) {
            double dx = foot.getX() * 2 + facing.getFrontOffsetX() + 1 - (origin.getX() * 2 + 1);
            double dy = foot.getY() - origin.getY();
            double dz = foot.getZ() * 2 + facing.getFrontOffsetZ() + 1 - (origin.getZ() * 2 + 1);
            return dx * dx + 4D * dy * dy + dz * dz;
        }
    }

    /** A resolved bed: both half positions and whether both were actually observed. */
    static final class Bed {
        final BlockPos foot;
        final BlockPos head;
        final EnumFacing facing;
        final boolean complete;

        Bed(BlockPos foot, BlockPos head, EnumFacing facing, boolean complete) {
            this.foot = foot; this.head = head; this.facing = facing; this.complete = complete;
        }

        double centerX() { return (foot.getX() + head.getX()) / 2D + .5D; }
        double centerY() { return foot.getY() + .5D; }
        double centerZ() { return (foot.getZ() + head.getZ()) / 2D + .5D; }
    }
}
