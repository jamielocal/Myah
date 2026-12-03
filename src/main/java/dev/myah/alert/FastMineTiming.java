package dev.myah.alert;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.util.BlockPos;

/** Timing evidence only: animation packets never count as completed block breaks. */
final class FastMineTiming {
    private final Map<BlockPos, Group> digging = new HashMap<BlockPos, Group>();
    private final Map<Integer, ArrayDeque<Long>> evidence = new HashMap<Integer, ArrayDeque<Long>>();

    void progress(int entity, BlockPos position, int stage, int expectedTicks, long now) {
        prune(now);
        Group group = digging.get(position);
        if (stage < 0 || stage > 9) {
            if (group != null && group.players.containsKey(entity)) group.players.get(entity).stoppedAt = now;
            return;
        }
        if (group == null) {
            if (stage != 0 || expectedTicks <= 0) return;
            if (digging.size() >= 512) digging.clear();
            group = new Group();
            digging.put(position, group);
        }
        Dig dig = group.players.get(entity);
        if (dig == null || stage < dig.lastStage) {
            if (stage != 0 || expectedTicks <= 0) return;
            dig = new Dig(expectedTicks, now);
            group.players.put(entity, dig);
            if (group.players.size() > 1) group.contended = true;
        }
        if (stage > dig.lastStage) dig.stages++;
        dig.lastStage = stage;
        dig.lastAt = now;
        dig.stoppedAt = -1L;
        // A visible tool or buff change can only make the comparison more lenient.
        dig.expectedTicks = Math.min(dig.expectedTicks, expectedTicks);
    }

    Integer completed(BlockPos position, long now) {
        prune(now);
        Group group = digging.remove(position);
        if (group == null) return null;
        if (group.contended || group.players.size() != 1) {
            for (Integer entity : group.players.keySet()) evidence.remove(entity);
            return null;
        }
        Map.Entry<Integer, Dig> entry = group.players.entrySet().iterator().next();
        Dig dig = entry.getValue();
        boolean fast = isFast(dig.expectedTicks, now - dig.startedAt, dig.lastAt - dig.startedAt, dig.stages, dig.lastStage);
        ArrayDeque<Long> recent = evidence.get(entry.getKey());
        if (!fast) { evidence.remove(entry.getKey()); return null; }
        if (recent == null) { recent = new ArrayDeque<Long>(); evidence.put(entry.getKey(), recent); }
        recent.addLast(now);
        if (recent.size() < 3) return null;
        recent.clear();
        return entry.getKey();
    }

    void cancel(BlockPos position) { digging.remove(position); }
    void clear() { digging.clear(); evidence.clear(); }

    void prune(long now) {
        Iterator<Map.Entry<BlockPos, Group>> positions = digging.entrySet().iterator();
        while (positions.hasNext()) {
            Group group = positions.next().getValue();
            Iterator<Dig> players = group.players.values().iterator();
            while (players.hasNext()) {
                Dig dig = players.next();
                if (now - dig.lastAt > 3000L || (dig.stoppedAt >= 0 && now - dig.stoppedAt > 350L)) players.remove();
            }
            if (group.players.isEmpty()) positions.remove();
        }
        Iterator<ArrayDeque<Long>> histories = evidence.values().iterator();
        while (histories.hasNext()) {
            ArrayDeque<Long> history = histories.next();
            while (!history.isEmpty() && now - history.peekFirst() > 30000L) history.removeFirst();
            if (history.isEmpty()) histories.remove();
        }
    }

    static boolean isFast(int expectedTicks, long elapsed, long progression, int stages, int lastStage) {
        return expectedTicks >= 10 && elapsed >= 100L && progression >= 100L && stages >= 3 && lastStage >= 7
            && elapsed + 150D < expectedTicks * 50D * .65D;
    }

    private static final class Group {
        final Map<Integer, Dig> players = new HashMap<Integer, Dig>();
        boolean contended;
    }

    private static final class Dig {
        final long startedAt;
        long lastAt;
        long stoppedAt = -1L;
        int expectedTicks;
        int lastStage = -1;
        int stages;
        Dig(int ticks, long now) { expectedTicks = ticks; startedAt = now; lastAt = now; }
    }
}
