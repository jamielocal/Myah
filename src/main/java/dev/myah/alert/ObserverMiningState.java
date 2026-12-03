package dev.myah.alert;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.util.BlockPos;

/** Completed animation stage association, including the source's stage-255 completion convention. */
final class ObserverMiningState {
    private final Map<UUID, Animation> players = new HashMap<UUID, Animation>();
    private final Map<BlockPos, Animation> blocks = new HashMap<BlockPos, Animation>();

    void animation(UUID player, int entity, BlockPos position, int stage) {
        Animation previous = players.get(player);
        if (previous != null && stage == 255) blocks.put(position, previous);
        players.put(player, new Animation(entity, stage));
    }

    Animation completed(BlockPos position) { return blocks.remove(position); }
    void clear() { players.clear(); blocks.clear(); }

    static final class Animation {
        final int entity, stage;
        Animation(int entity, int stage) { this.entity = entity; this.stage = stage; }
    }
}
