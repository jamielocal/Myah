package dev.myah.command;

import dev.myah.chat.MyahChat;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.BlockPos;

/** Short forms of party commands: {@code /pt}, {@code /pk} and {@code /pp}. */
public final class CommandPartyShortcut extends CommandBase {
    private final String name;
    private final String action;

    public CommandPartyShortcut(String name, String action) {
        this.name = name;
        this.action = action;
    }

    @Override public String getCommandName() { return name; }
    @Override public String getCommandUsage(ICommandSender sender) { return "/" + name + " <player>"; }
    @Override public int getRequiredPermissionLevel() { return 0; }

    @Override public void processCommand(ICommandSender sender, String[] args) {
        String command = expand(action, args);
        if (command == null) { MyahChat.info("Usage: " + getCommandUsage(sender)); return; }
        Minecraft minecraft = Minecraft.getMinecraft();
        // EntityPlayerSP.sendChatMessage goes straight to the server, bypassing client commands.
        if (minecraft.thePlayer != null) minecraft.thePlayer.sendChatMessage(command);
    }

    @Override public List<String> addTabCompletionOptions(ICommandSender sender, String[] args, BlockPos position) {
        return args.length == 1 ? getListOfStringsMatchingLastWord(args, CommandPlayer.lobbyPlayers()) : Collections.<String>emptyList();
    }

    /** The server command for these arguments, or null when no valid player name was given. */
    static String expand(String action, String[] args) {
        if (args.length != 1 || !CommandPlayer.validName(args[0])) return null;
        return "/p " + action + " " + args[0];
    }
}
