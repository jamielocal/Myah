package dev.myah.party;

import dev.myah.config.MyahConfig;
import dev.myah.player.PartyStatsService;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;

/** Small, opt-in Party chat command handler. */
public final class PartyUtilsService {
    static final long COMMAND_COOLDOWN_MS = 5000L;
    private static final Pattern PARTY_MESSAGE = Pattern.compile("(?i)^\\s*party\\s*>\\s*(?:\\[[^]]+\\]\\s*)*[A-Za-z0-9_]{1,16}\\s*:\\s*(.+?)\\s*$");
    private static final Pattern PLAYER = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private final MyahConfig config;
    private final PartyStatsService stats;
    private long lastCommand;
    private long requestId;
    private String lastQueue;

    public PartyUtilsService(MyahConfig config, PartyStatsService stats) {
        this.config = config;
        this.stats = stats;
    }

    public void onChat(String message) {
        if (!config.automation.partyUtils || !onHypixel()) return;
        String commandText = commandText(message);
        if (commandText == null || commandText.isEmpty()) return;
        String[] parts = commandText.split("\\s+");
        String command = parts[0].toLowerCase(Locale.ROOT);
        if ("!help".equals(command) && parts.length == 1) {
            if (claim()) sendParty("!rq <1v|2v|3v|4v|4v4>  !stats <player>  !p <player>  !p kick <player>");
        } else if ("!rq".equals(command)) {
            if (!claim()) return;
            if (parts.length > 2) { sendParty("Usage: !rq <1v|2v|3v|4v|4v4>"); return; }
            String queue = parts.length == 1 ? lastQueue : queueId(parts[1]);
            if (queue == null) { sendParty(parts.length == 1 ? "No last queue is set." : "Unknown mode. Use 1v, 2v, 3v, 4v, or 4v4."); return; }
            lastQueue = queue;
            send("/play " + queue);
            sendParty("Queued " + mode(queue) + ".");
        } else if ("!stats".equals(command)) {
            if (!claim()) return;
            if (parts.length != 2 || !PLAYER.matcher(parts[1]).matches()) { sendParty("Usage: !stats <player>"); return; }
            final long request = ++requestId;
            final String name = parts[1];
            stats.lookupPlayer(name).whenComplete((result, failure) -> {
                if (request != requestId) return;
                sendParty(failure == null && result != null ? PartyStatsService.format(result) : name + ": unavailable");
            });
        } else if ("!p".equals(command)) {
            if (!claim()) return;
            if (parts.length == 3 && "kick".equalsIgnoreCase(parts[1]) && PLAYER.matcher(parts[2]).matches()) {
                send("/p kick " + parts[2]);
                sendParty("Kicking " + parts[2] + ".");
            } else if (parts.length == 2 && PLAYER.matcher(parts[1]).matches()) {
                send("/p " + parts[1]);
                sendParty("Inviting " + parts[1] + ".");
            } else sendParty("Usage: !p <player> or !p kick <player>");
        }
    }

    public void reset() {
        requestId++;
        lastCommand = 0L;
        lastQueue = null;
    }

    static String commandText(String message) {
        Matcher matcher = PARTY_MESSAGE.matcher(message == null ? "" : message);
        return matcher.matches() ? matcher.group(1).trim() : null;
    }

    static String queueId(String mode) {
        if (mode == null) return null;
        if ("1v".equalsIgnoreCase(mode)) return "bedwars_eight_one";
        if ("2v".equalsIgnoreCase(mode)) return "bedwars_eight_two";
        if ("3v".equalsIgnoreCase(mode)) return "bedwars_four_three";
        if ("4v".equalsIgnoreCase(mode)) return "bedwars_four_four";
        if ("4v4".equalsIgnoreCase(mode)) return "bedwars_two_four";
        return null;
    }

    private boolean claim() {
        long now = System.currentTimeMillis();
        if (now - lastCommand < COMMAND_COOLDOWN_MS) return false;
        lastCommand = now;
        return true;
    }

    /** Replies to the party through the same bounded outgoing chat queue as commands. */
    private void sendParty(String message) {
        dev.myah.chat.LocalChatQueue.send(dev.myah.chat.PartyMessage.command(message),
            () -> config.automation.partyUtils && onHypixel(), 15000L);
    }

    private void send(String message) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            Minecraft minecraft = Minecraft.getMinecraft();
            if (minecraft.thePlayer != null && onHypixel()) dev.myah.chat.LocalChatQueue.send(message, 10000L);
        });
    }

    private boolean onHypixel() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer == null || minecraft.getCurrentServerData() == null) return false;
        String host = minecraft.getCurrentServerData().serverIP;
        if (host == null) return false;
        host = host.toLowerCase(Locale.ROOT).split(":", 2)[0];
        return "hypixel.net".equals(host) || host.endsWith(".hypixel.net");
    }

    private static String mode(String queue) {
        if ("bedwars_eight_one".equals(queue)) return "1v";
        if ("bedwars_eight_two".equals(queue)) return "2v";
        if ("bedwars_four_three".equals(queue)) return "3v";
        if ("bedwars_four_four".equals(queue)) return "4v";
        return "4v4";
    }
}
