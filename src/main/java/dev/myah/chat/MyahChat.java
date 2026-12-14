package dev.myah.chat;

import dev.myah.api.flags.PlayerFlag;
import dev.myah.core.MyahCore;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.event.ClickEvent;
import net.minecraft.event.HoverEvent;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatStyle;

/** Centralizes local chat output so client messages stay consistent and never reach a server. */
public final class MyahChat {
    private static final char SECTION = '\u00a7';
    private static final char[] RAINBOW = {'c', '6', 'e', 'a', 'b', '9', 'd'};

    private MyahChat() { }

    public static void info(final String message) {
        send(format(message));
    }

    /** IRC content is intentionally shown verbatim; users opt into this unmoderated channel. */
    public static void irc(final String username, final long uid, final String message) {
        send(formatIrc(username, uid, message));
    }

    static String formatIrc(String username, long uid, String message) {
        // The server no longer sends account ids with IRC messages; show the tag only if one is present.
        return "\u00a77[\u00a7f" + safe(username) + (uid > 0 ? "\u00a78#\u00a7d" + uid : "")
            + "\u00a77] : \u00a7f" + message;
    }

    /** A local join notice with a clickable party invite for the friend's current Minecraft name. */
    public static void friendJoined(final String username, final String minecraftName) {
        Minecraft minecraft = Minecraft.getMinecraft();
        minecraft.addScheduledTask(new Runnable() {
            @Override public void run() {
                Minecraft client = Minecraft.getMinecraft();
                if (client.thePlayer == null) return;
                ChatComponentText line = new ChatComponentText(PlayerNames.colorize("\u00a77[\u00a7fmyah\u00a77] \u00a7f" + username + " joined as " + minecraftName));
                ChatComponentText invite = new ChatComponentText(" \u00a7a[Invite]");
                invite.setChatStyle(new ChatStyle().setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/p " + minecraftName)));
                line.appendSibling(invite);
                client.thePlayer.addChatMessage(line);
            }
        });
    }

    /** Compact local tag notice; hover text retains the exact provider detail. */
    public static void flagged(final String username, final List<PlayerFlag> source) {
        final List<PlayerFlag> flags = alertFlags(source);
        if (flags.isEmpty()) return;
        Minecraft.getMinecraft().addScheduledTask(new Runnable() {
            @Override public void run() {
                Minecraft client = Minecraft.getMinecraft();
                if (client.thePlayer == null) return;
                ChatComponentText line = new ChatComponentText(PlayerNames.colorize("\u00a77[\u00a7fmyah\u00a77] \u00a7f" + safe(username) + " \u00a78| \u00a7cTags: \u00a7f" + flagPlatforms(flags) + " \u00a77"));
                for (String icon : new String[] {"sniper", "cheater", "caution", "closet"}) {
                    List<PlayerFlag> matching = flagsForIcon(flags, icon);
                    if (matching.isEmpty()) continue;
                    ChatComponentText part = new ChatComponentText(iconText(icon) + " ");
                    part.setChatStyle(new ChatStyle().setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        new ChatComponentText(PlayerNames.colorize(flagHover(username, matching))))));
                    line.appendSibling(part);
                }
                client.thePlayer.addChatMessage(line);
            }
        });
    }

    /** Announces a reviewed Myah API tag with one hoverable reason icon. */
    public static void myahFlagged(final String username, final List<PlayerFlag> source) {
        final List<PlayerFlag> flags = new ArrayList<PlayerFlag>();
        if (source != null) for (PlayerFlag flag : source) {
            if (flag != null && "myah".equalsIgnoreCase(flag.getProviderId())) flags.add(flag);
        }
        if (flags.isEmpty()) return;
        Minecraft.getMinecraft().addScheduledTask(new Runnable() {
            @Override public void run() {
                Minecraft client = Minecraft.getMinecraft();
                if (client.thePlayer == null) return;
                ChatComponentText line = new ChatComponentText(PlayerNames.colorize("\u00a77[\u00a7fmyah\u00a77] \u00a7f" + safe(username) + " is flagged! "));
                ChatComponentText icon = new ChatComponentText(iconText("caution"));
                icon.setChatStyle(new ChatStyle().setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                    new ChatComponentText(myahHover(flags)))));
                line.appendSibling(icon);
                client.thePlayer.addChatMessage(line);
            }
        });
    }

    private static void send(final String message) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.isCallingFromMinecraftThread()) {
            if (minecraft.thePlayer != null) minecraft.thePlayer.addChatMessage(new ChatComponentText(PlayerNames.colorize(message)));
            return;
        }
        minecraft.addScheduledTask(new Runnable() {
            @Override public void run() {
                Minecraft client = Minecraft.getMinecraft();
                if (client.thePlayer != null) client.thePlayer.addChatMessage(new ChatComponentText(PlayerNames.colorize(message)));
            }
        });
    }

    private static String format(String message) {
        String safe = stripFormatting(message == null ? "" : message);
        boolean rainbow = MyahCore.isAvailable() && MyahCore.get().config().get().appearance.rainbowChat;
        if (!rainbow) return "\u00a77[\u00a7fmyah\u00a77] \u00a78| \u00a7f" + safe;
        return "\u00a77[" + colorize("myah") + "\u00a77] \u00a78| \u00a7f" + safe;
    }

    static String flagPlatforms(List<PlayerFlag> flags) {
        Set<String> platforms = new LinkedHashSet<String>();
        for (PlayerFlag flag : flags) platforms.add(platform(flag));
        StringBuilder result = new StringBuilder();
        for (String value : platforms) {
            if (result.length() > 0) result.append(", ");
            result.append(value);
        }
        return result.toString();
    }

    static String flagHover(String username, List<PlayerFlag> flags) {
        StringBuilder result = new StringBuilder();
        for (PlayerFlag flag : flags) {
            if (result.length() > 0) result.append('\n');
            result.append(safe(username)).append(" | ").append(flagType(flag)).append(" | ")
                .append(flagDetails(flag)).append(" | ").append(platformCode(flag));
        }
        return result.toString();
    }

    static String myahHover(List<PlayerFlag> flags) {
        StringBuilder result = new StringBuilder();
        if (flags != null) for (PlayerFlag flag : flags) {
            if (flag == null || !"myah".equalsIgnoreCase(flag.getProviderId())) continue;
            if (result.length() > 0) result.append('\n');
            String reason = safe(flag.getDescription());
            result.append(reason.isEmpty() ? safe(flag.getTag()) : reason);
        }
        return result.toString();
    }

    private static List<PlayerFlag> alertFlags(List<PlayerFlag> source) {
        List<PlayerFlag> flags = new ArrayList<PlayerFlag>();
        if (source == null) return flags;
        for (PlayerFlag flag : source) if (flag != null && alertProvider(flag)) flags.add(flag);
        return flags;
    }

    private static List<PlayerFlag> flagsForIcon(List<PlayerFlag> flags, String icon) {
        List<PlayerFlag> matching = new ArrayList<PlayerFlag>();
        for (PlayerFlag flag : flags) if (icon.equals(flagIcon(flag))) matching.add(flag);
        return matching;
    }

    private static boolean alertProvider(PlayerFlag flag) {
        String provider = flag.getProviderId();
        return "local".equalsIgnoreCase(provider) || "urchin".equalsIgnoreCase(provider);
    }

    private static String platform(PlayerFlag flag) {
        if ("urchin".equalsIgnoreCase(flag.getProviderId())) return "Urchin";
        return "Blacklist";
    }

    private static String platformCode(PlayerFlag flag) {
        if ("urchin".equalsIgnoreCase(flag.getProviderId())) return "U";
        return "B";
    }

    private static String flagIcon(PlayerFlag flag) {
        String value = (flag.getTag() + ' ' + flag.getDescription()).toLowerCase(java.util.Locale.ROOT);
        if (value.contains("sniper")) return "sniper";
        if (value.contains("closet")) return "closet";
        if (value.contains("blatant") || value.contains("confirmed")) return "cheater";
        return "caution";
    }

    private static String flagType(PlayerFlag flag) {
        String icon = flagIcon(flag);
        if ("sniper".equals(icon)) return "Sniper";
        if ("closet".equals(icon)) return "Closet Cheater";
        if ("cheater".equals(icon)) return (flag.getTag() + ' ' + flag.getDescription()).toLowerCase(java.util.Locale.ROOT).contains("confirmed")
            ? "Confirmed Cheater" : "Blatant Cheater";
        return "Caution";
    }

    static String iconText(String icon) {
        if ("sniper".equals(icon)) return "\u00a7e[S]";
        if ("cheater".equals(icon)) return "\u00a7c[X]";
        if ("closet".equals(icon)) return "\u00a7b[C]";
        return "\u00a76[!]";
    }

    private static String flagDetails(PlayerFlag flag) {
        String value = safe(flag.getDescription());
        String prefix = platform(flag).toLowerCase(java.util.Locale.ROOT);
        if (value.toLowerCase(java.util.Locale.ROOT).startsWith(prefix)) {
            int separator = value.indexOf(':');
            if (separator >= 0) value = value.substring(separator + 1).trim();
        }
        return value.isEmpty() ? safe(flag.getTag()) : value;
    }

    private static String safe(String value) {
        String clean = stripFormatting(value == null ? "" : value).replace('\r', ' ').replace('\n', ' ').trim();
        return clean.length() <= 240 ? clean : clean.substring(0, 237) + "...";
    }

    private static String colorize(String text) {
        StringBuilder result = new StringBuilder();
        int color = 0;
        for (int index = 0; index < text.length(); index++) {
            char value = text.charAt(index);
            if (Character.isWhitespace(value)) {
                result.append(value);
            } else {
                result.append(SECTION).append(RAINBOW[color++ % RAINBOW.length]).append(value);
            }
        }
        return result.toString();
    }

    private static String stripFormatting(String text) {
        StringBuilder result = new StringBuilder(text.length());
        for (int index = 0; index < text.length(); index++) {
            char value = text.charAt(index);
            if (value == SECTION && index + 1 < text.length()) {
                index++;
                continue;
            }
            if (value != '\r' && value != '\n') result.append(value);
        }
        return result.toString();
    }
}
