package dev.myah.command;

import dev.myah.chat.MyahChat;
import dev.myah.core.MyahCore;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.BlockPos;

/** {@code /sm} shouts the saved message; {@code /sm set <message>} saves it. */
public final class CommandShoutMessage extends CommandBase {
    /** Minecraft chat packets are limited to 100 characters, and "/shout " uses 7 of them. */
    static final int MAX_MESSAGE_LENGTH = 100 - "/shout ".length();

    @Override public String getCommandName() { return "sm"; }
    @Override public String getCommandUsage(ICommandSender sender) { return "/sm [set <message>]"; }
    @Override public int getRequiredPermissionLevel() { return 0; }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length > 0 && "set".equalsIgnoreCase(args[0])) {
            String message = normalize(joinFrom(args, 1));
            if (message.isEmpty()) { MyahChat.info("Usage: /sm set <message>"); return; }
            MyahCore.get().config().get().automation.shoutMessage = message;
            MyahCore.get().config().saveSoon();
            MyahChat.info("Shout message set to: " + message);
            return;
        }
        if (args.length > 0) { MyahChat.info("Usage: " + getCommandUsage(sender)); return; }
        String command = shoutCommand(MyahCore.get().config().get().automation.shoutMessage);
        if (command == null) { MyahChat.info("No shout message set. Use /sm set <message>"); return; }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer == null) return;
        // EntityPlayerSP.sendChatMessage goes straight to the server, bypassing client commands.
        minecraft.thePlayer.sendChatMessage(command);
    }

    @Override public List<String> addTabCompletionOptions(ICommandSender sender, String[] args, BlockPos position) {
        return args.length == 1 && "set".startsWith(args[0].toLowerCase(Locale.ROOT))
            ? Collections.singletonList("set") : Collections.<String>emptyList();
    }

    /** The server command to send, or null when no message is saved. */
    static String shoutCommand(String message) {
        String value = normalize(message);
        return value.isEmpty() ? null : "/shout " + value;
    }

    /** Trims, drops formatting codes and control characters the server rejects, and fits the chat limit. */
    public static String normalize(String message) {
        if (message == null) return "";
        StringBuilder out = new StringBuilder();
        for (int index = 0; index < message.length(); index++) {
            char character = message.charAt(index);
            if (character == '§') index++; // drop the formatting code and its colour/style letter
            else if (Character.isWhitespace(character)) out.append(' ');
            else if (character >= ' ' && character != 127) out.append(character);
        }
        String value = out.toString().trim().replaceAll(" {2,}", " ");
        return value.length() > MAX_MESSAGE_LENGTH ? value.substring(0, MAX_MESSAGE_LENGTH).trim() : value;
    }

    private static String joinFrom(String[] args, int start) {
        StringBuilder out = new StringBuilder();
        for (int index = start; index < args.length; index++) {
            if (out.length() > 0) out.append(' ');
            out.append(args[index]);
        }
        return out.toString();
    }
}
