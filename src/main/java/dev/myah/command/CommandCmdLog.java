package dev.myah.command;

import dev.myah.chat.MyahChat;
import java.util.List;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.BlockPos;

/** Logs NPC and menu interactions that may trigger server-side commands. */
public final class CommandCmdLog extends CommandBase {
    private static volatile boolean enabled;

    @Override public String getCommandName() { return "cmdlog"; }
    @Override public String getCommandUsage(ICommandSender sender) { return "/cmdlog"; }
    @Override public int getRequiredPermissionLevel() { return 0; }

    @Override public void processCommand(ICommandSender sender, String[] args) {
        if (args.length != 0) { MyahChat.info("Usage: /cmdlog"); return; }
        enabled = !enabled;
        MyahChat.info(enabled
            ? "Command click logging enabled. Click an NPC or menu item; run /cmdlog again to stop."
            : "Command click logging disabled.");
    }

    @Override public List<String> addTabCompletionOptions(ICommandSender sender, String[] args, BlockPos position) {
        return java.util.Collections.emptyList();
    }

    public static boolean isEnabled() { return enabled; }
}
