package dev.myah.core;

import dev.myah.chat.MyahChat;
import dev.myah.config.MyahConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.network.NetworkPlayerInfo;

/** Passive local connection warnings; packet stalls are observable, individual dropped packets are not. */
public final class ConnectionAlertService {
    private final MyahConfig config;
    private volatile long lastPacketAt;
    private String server = "";
    private int lastPing = -1;
    private long lastPingAlert;
    private long lastStallAlert;
    private long lastBackendAlert;

    public ConnectionAlertService(MyahConfig config) { this.config = config; }

    public void onPacket() { lastPacketAt = System.currentTimeMillis(); }
    public void onConnected() { lastPacketAt = System.currentTimeMillis(); lastPing = -1; }
    public void onChat(String message) {
        if (!config.connectionAlerts.enabled || message == null) return;
        String text = message.toLowerCase(java.util.Locale.ROOT);
        long now = System.currentTimeMillis();
        if ((text.contains("sending you to") || text.contains("transferred to")) && now - lastBackendAlert >= 3000L) {
            lastBackendAlert = now;
            MyahChat.info("Connection alert: server backend changed");
        }
    }
    public void onDisconnected() {
        if (config.connectionAlerts.enabled && !server.isEmpty()) MyahChat.info("Connection alert: disconnected/kicked from " + server);
        server = ""; lastPing = -1; lastPacketAt = 0L;
    }

    public void tick() {
        if (!config.connectionAlerts.enabled) return;
        Minecraft minecraft = Minecraft.getMinecraft();
        ServerData data = minecraft.getCurrentServerData();
        String current = data == null || data.serverIP == null ? "" : data.serverIP.trim();
        if (!current.equals(server)) {
            if (!server.isEmpty() && !current.isEmpty()) MyahChat.info("Connection alert: server changed " + server + " -> " + current);
            server = current;
            lastPacketAt = System.currentTimeMillis();
            lastPing = -1;
        }
        if (current.isEmpty() || minecraft.thePlayer == null || minecraft.getNetHandler() == null) return;
        NetworkPlayerInfo info = minecraft.getNetHandler().getPlayerInfo(minecraft.thePlayer.getUniqueID());
        int ping = info == null ? -1 : info.getResponseTime();
        long now = System.currentTimeMillis();
        if (isPingSpike(lastPing, ping) && now - lastPingAlert >= 10000L) {
            lastPingAlert = now;
            MyahChat.info("Connection alert: ping spike " + lastPing + "ms -> " + ping + "ms");
        }
        if (ping >= 0) lastPing = ping;
        if (lastPacketAt > 0L && now - lastPacketAt >= 5000L && now - lastStallAlert >= 10000L) {
            lastStallAlert = now;
            MyahChat.info("Connection alert: packet stall for " + ((now - lastPacketAt) / 1000L) + "s");
        }
    }

    static boolean isPingSpike(int previous, int current) { return previous >= 0 && current >= 300 && current - previous >= 150; }
}
