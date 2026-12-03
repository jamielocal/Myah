package dev.myah.chat;

import net.minecraft.util.EnumChatFormatting;

/** Shared format for generated party messages, within Minecraft 1.8's command length limit. */
public final class PartyMessage {
    private PartyMessage() { }

    public static String command(String message) {
        String text = "[Myah] : " + EnumChatFormatting.getTextWithoutFormattingCodes(message == null ? "" : message)
            .replaceAll("[\\p{Cntrl}]", " ");
        return "/pc " + (text.length() > 96 ? text.substring(0, 93) + "..." : text);
    }
}
