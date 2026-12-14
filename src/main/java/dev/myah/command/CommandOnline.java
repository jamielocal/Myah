package dev.myah.command;

import dev.myah.chat.MyahChat;
import dev.myah.core.MyahCore;
import dev.myah.player.OnlineStatus;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.BlockPos;

/** {@code /online <user>}: shows whether a player is on Hypixel right now. */
public final class CommandOnline extends CommandBase {
    @Override public String getCommandName() { return "online"; }
    @Override public String getCommandUsage(ICommandSender sender) { return "/online <user>"; }
    @Override public int getRequiredPermissionLevel() { return 0; }

    @Override public void processCommand(ICommandSender sender, String[] args) {
        if (args.length != 1 || !CommandPlayer.validName(args[0])) { MyahChat.info("Usage: /online <user>"); return; }
        final String requested = args[0];
        final MyahCore core = MyahCore.get();
        MyahChat.info("Checking " + requested + "...");
        core.usernameResolver().resolve(requested)
            .thenCompose(player -> OnlineStatus.lookup(core, player.getUuid(), player.getName()))
            .whenComplete((line, failure) -> Minecraft.getMinecraft().addScheduledTask(() ->
                MyahChat.info(failure == null ? line : "Could not check " + requested + " (unknown player or service unavailable)")));
    }

    @Override public List<String> addTabCompletionOptions(ICommandSender sender, String[] args, BlockPos position) {
        return args.length == 1 ? getListOfStringsMatchingLastWord(args, CommandPlayer.lobbyPlayers()) : Collections.<String>emptyList();
    }
}
