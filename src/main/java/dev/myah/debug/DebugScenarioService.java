package dev.myah.debug;

import dev.myah.api.flags.PlayerFlag;
import dev.myah.api.stats.PlayerStatsResult;
import dev.myah.bedwars.BedWarsGameDetector;
import dev.myah.notification.NotificationManager;
import dev.myah.notification.NotificationType;
import dev.myah.player.PlayerTracker;
import com.mojang.authlib.GameProfile;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.network.play.server.S38PacketPlayerListItem;
import net.minecraft.util.EnumChatFormatting;

/** Developer-only fixtures. They live solely in PlayerTracker memory and never touch flags.json. */
public final class DebugScenarioService {
    private static final UUID LOCAL_FLAG_PLAYER = debugUuid("local-flag-player");
    private static final UUID URCHIN_PLAYER = debugUuid("urchin-player");
    private final PlayerTracker players;
    private final NotificationManager notifications;
    private final BedWarsGameDetector games;
    private volatile boolean ultPacketDebug;

    public DebugScenarioService(PlayerTracker players, NotificationManager notifications, BedWarsGameDetector games) {
        this.players = players;
        this.notifications = notifications;
        this.games = games;
    }

    public void fakeUuidFlag() {
        players.fixture(LOCAL_FLAG_PLAYER, "LocalWatch",
            stats(LOCAL_FLAG_PLAYER, "LocalWatch", 48, 1.18D, 0.86D, 0.91D, 0));
        players.addFixtureFlag(LOCAL_FLAG_PLAYER, new PlayerFlag("debug-local", "Watch",
            "Simulated local UUID flag. This is not persisted to flags.json.", 1D, System.currentTimeMillis()));
        notifications.show("Local UUID flag", "LocalWatch has a simulated Watch flag.",
            NotificationType.WARNING, "debug-local-flag");
    }

    public void fakeUrchinWarning() {
        players.fixture(URCHIN_PLAYER, "UrchinSample",
            stats(URCHIN_PLAYER, "UrchinSample", 203, 9.67D, 3.84D, 1.92D, 24));
        players.addFixtureFlag(URCHIN_PLAYER, new PlayerFlag("urchin", "Sniper (U)",
            "Urchin Sniper: Simulated provider warning. No Urchin request was made.", .78D, System.currentTimeMillis()));
        notifications.show("Urchin advisory", "UrchinSample has a simulated provider warning.",
            NotificationType.WARNING, "debug-urchin-warning");
    }

    public void loadMockData() {
        players.clearFixtures();
        fixture("Skydeaf", 138, 8.96D, 3.77D, 1.86D, 12);
        fixture("D3ADP001", 134, 6.55D, 2.63D, 1.44D, 8);
        fixture("Yqmo", 140, 3.12D, 1.42D, .91D, 0);
        UUID flagged = fixture("YouGotTricked", 24, .75D, .52D, .63D, 0);
        players.addFixtureFlag(flagged, new PlayerFlag("debug-local", "Watch",
            "Mock UI fixture", .9D, System.currentTimeMillis()));
        notifications.show("Mock overlay data", "Loaded local UI fixtures; no player or provider data was saved.",
            NotificationType.INFO, "debug-mock-overlay");
    }

    public void forceGameStart() {
        games.forceGameStart();
        notifications.show("BedWars game start", "Game-start mode is forced for this client session.",
            NotificationType.INFO, "debug-game-start");
    }

    public boolean toggleUltPacketDebug() {
        ultPacketDebug = !ultPacketDebug;
        return ultPacketDebug;
    }

    /** Logs only profile fields the server already included in received S38 updates. */
    public void inspectPlayerListPacket(S38PacketPlayerListItem packet) {
        if (!ultPacketDebug || games.getState() != dev.myah.bedwars.BedWarsGameState.LOBBY || packet == null) return;
        for (S38PacketPlayerListItem.AddPlayerData entry : packet.getEntries()) {
            GameProfile profile = entry.getProfile();
            if (profile == null) continue;
            String display = entry.getDisplayName() == null ? "" : EnumChatFormatting.getTextWithoutFormattingCodes(entry.getDisplayName().getUnformattedText());
            MyahLog.info("[ult] S38 " + packet.getAction() + " uuid=" + profile.getId() + " username=" + profile.getName()
                + " display=" + display + " ping=" + entry.getPing() + " gameMode=" + entry.getGameMode());
        }
    }

    private UUID fixture(String name, int stars, double fkdr, double kdr, double wlr, int winstreak) {
        UUID uuid = debugUuid("fixture-" + name);
        players.fixture(uuid, name, stats(uuid, name, stars, fkdr, kdr, wlr, winstreak));
        return uuid;
    }

    private static PlayerStatsResult stats(UUID uuid, String name, int stars, double fkdr, double kdr, double wlr, int winstreak) {
        return new PlayerStatsResult(uuid, name, false, stars, fkdr, kdr, wlr, winstreak, "AVAILABLE");
    }

    private static UUID debugUuid(String name) {
        return UUID.nameUUIDFromBytes(("myah-debug:" + name).getBytes(StandardCharsets.UTF_8));
    }
}
