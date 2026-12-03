package dev.myah.alert;

import dev.myah.bedwars.BedWarsGameState;
import dev.myah.chat.MyahChat;
import dev.myah.config.AnticheatMemoryStore;
import dev.myah.config.MyahConfig;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.world.World;

public final class AnticheatMemoryService {
    private final MyahConfig config;
    private final AnticheatMemoryStore store;
    private final Set<UUID> seen = new HashSet<UUID>();
    private World world;
    private BedWarsGameState state = BedWarsGameState.UNKNOWN;

    public AnticheatMemoryService(MyahConfig config, AnticheatMemoryStore store) {
        this.config = config;
        this.store = store;
    }

    public void tick(Minecraft minecraft, BedWarsGameState next) {
        if (world != minecraft.theWorld || next == BedWarsGameState.PRE_GAME && state != next) seen.clear();
        world = minecraft.theWorld;
        state = next;
        if (!config.detection.memory || world == null || minecraft.thePlayer == null || minecraft.getNetHandler() == null) return;
        for (NetworkPlayerInfo info : minecraft.getNetHandler().getPlayerInfoMap()) {
            UUID uuid = info.getGameProfile().getId();
            if (uuid == null || uuid.equals(minecraft.thePlayer.getUniqueID())) continue;
            String check = encounter(uuid);
            if (check != null) MyahChat.info("AntiCheat Memory | " + info.getGameProfile().getName()
                + " previously flagged: " + check + " (past local observation).");
        }
    }

    String encounter(UUID uuid) {
        return config.detection.memory && seen.add(uuid) ? store.previousCheck(uuid) : null;
    }

    public void record(UUID uuid, String name, String check) {
        if (config.detection.memory) {
            seen.add(uuid);
            store.record(uuid, name, check, System.currentTimeMillis());
        }
    }

    public void resetQueue() { seen.clear(); world = null; state = BedWarsGameState.UNKNOWN; }
}
