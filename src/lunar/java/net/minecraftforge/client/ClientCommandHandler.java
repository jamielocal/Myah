package net.minecraftforge.client;

import net.minecraft.command.CommandHandler;
import net.minecraft.command.ICommandSender;

public final class ClientCommandHandler extends CommandHandler {
    public static final ClientCommandHandler instance = new ClientCommandHandler();
    private ClientCommandHandler() { }

    @Override public int executeCommand(ICommandSender sender, String message) {
        String command = message.startsWith("/") ? message.substring(1) : message;
        String name = command.split(" ", 2)[0];
        return getCommands().containsKey(name) ? super.executeCommand(sender, message) : 0;
    }
}
