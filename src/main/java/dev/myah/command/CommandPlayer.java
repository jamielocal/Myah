package dev.myah.command;

import dev.myah.chat.MyahChat;
import dev.myah.ui.ClientEvents;
import dev.myah.ui.screen.PlayerProfileScreen;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.BlockPos;

/** Local player-inspector command; it never sends /player to the current server. */
public final class CommandPlayer extends CommandBase {
    @Override public String getCommandName() { return "player"; }
    @Override public String getCommandUsage(ICommandSender sender) { return "/player [username]"; }
    @Override public int getRequiredPermissionLevel() { return 0; }

    @Override public void processCommand(ICommandSender sender, String[] args) {
        if (args.length == 0) { showLobbyPlayers(); return; }
        if (args.length != 1 || !validName(args[0])) { MyahChat.info("Usage: /player [username]"); return; }
        ClientEvents.openAfterChat(new PlayerProfileScreen(args[0]));
    }

    @Override public List<String> addTabCompletionOptions(ICommandSender sender, String[] args, BlockPos position) {
        return args.length == 1 ? getListOfStringsMatchingLastWord(args, lobbyPlayers()) : java.util.Collections.<String>emptyList();
    }

    private static void showLobbyPlayers() {
        List<String> players = lobbyPlayers();
        if (players.isEmpty()) { MyahChat.info("No lobby players are available from the tab list."); return; }
        for (String line : lobbyLines(players)) MyahChat.info(line);
    }

    static List<String> lobbyPlayers() {
        Minecraft minecraft = Minecraft.getMinecraft();
        Set<String> loaded = new LinkedHashSet<String>();
        if (minecraft.theWorld != null) for (Object value : minecraft.theWorld.playerEntities) {
            if (value instanceof EntityPlayer) loaded.add(((EntityPlayer) value).getName().toLowerCase(java.util.Locale.ROOT));
        }
        Set<String> names = new LinkedHashSet<String>();
        if (minecraft.getNetHandler() == null) return new ArrayList<String>(names);
        for (NetworkPlayerInfo info : minecraft.getNetHandler().getPlayerInfoMap()) {
            String name = info.getGameProfile() == null ? "" : info.getGameProfile().getName();
            if (!validName(name)) continue;
            if (info.getResponseTime() > 0 || loaded.contains(name.toLowerCase(java.util.Locale.ROOT))) names.add(name);
        }
        return new ArrayList<String>(names);
    }

    static List<String> lobbyLines(List<String> players) {
        List<String> lines = new ArrayList<String>();
        StringBuilder line = new StringBuilder("Lobby players (").append(players.size()).append("): ");
        for (String player : players) {
            if (line.length() > 120) { lines.add(line.toString()); line.setLength(0); line.append("Lobby players: "); }
            if (line.charAt(line.length() - 1) != ' ') line.append(", ");
            line.append(player);
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines;
    }

    static boolean validName(String value) { return value != null && value.matches("[A-Za-z0-9_]{1,16}"); }
}
