package dev.myah.alert;

import dev.myah.chat.MyahChat;
import dev.myah.config.MyahConfig;
import dev.myah.notification.NotificationManager;
import dev.myah.notification.NotificationType;
import dev.myah.player.TrackedPlayer;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import dev.myah.bedwars.BedWarsGameState;

/** Private risk advisories, announced once per player per queue/game. */
public final class HackerAlertService {
    private final MyahConfig config; private final NotificationManager notifications;
    private final Set<UUID> alerted = new HashSet<UUID>();
    private Object world;
    private BedWarsGameState state = BedWarsGameState.UNKNOWN;
    public HackerAlertService(MyahConfig config, NotificationManager notifications) { this.config = config; this.notifications = notifications; }
    public void inspect(TrackedPlayer player, boolean defaultSkin) {
        HackerRisk risk = HackerRisk.evaluate(player.getName(), player.getStats(), defaultSkin, System.currentTimeMillis());
        player.setHackerRisk(risk);
        if (!config.detection.hackerAlert || !risk.isAdvisory()) return;
        if (!firstNotice(player.getUuid())) return;
        String reason = risk.getReasons().isEmpty() ? "statistical indicators" : risk.getReasons().get(0);
        String message = player.getName() + " risk " + risk.getScore() + ": " + reason;
        notifications.show("HackerAlert", message, NotificationType.WARNING, "hacker-risk-" + player.getUuid());
        MyahChat.info("HackerAlert | " + message);
    }
    boolean firstNotice(UUID uuid) { return alerted.add(uuid); }

    public void updateGame(Object currentWorld, BedWarsGameState next) {
        if (world != currentWorld || next == BedWarsGameState.PRE_GAME
            && state != BedWarsGameState.PRE_GAME) alerted.clear();
        world = currentWorld;
        state = next;
    }

    public void clear() { alerted.clear(); world = null; state = BedWarsGameState.UNKNOWN; }
}
